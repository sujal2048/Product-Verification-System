package product_verification_system.warehouse.service;

import com.opencsv.CSVReader;
import product_verification_system.warehouse.entity.UploadJob;
import product_verification_system.warehouse.entity.UploadStatus;
import product_verification_system.warehouse.repository.UploadJobRepository;
import product_verification_system.warehouse.util.CsvUtil;
import product_verification_system.warehouse.util.DateParseUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.postgresql.PGConnection;
import org.postgresql.copy.CopyManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.io.*;
import java.sql.Connection;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

/**
 * The bulk-import "hot path". Millions of rows are handled by:
 *  1. Streaming the CSV off disk (never loading the whole file into memory).
 *  2. Pushing validated rows into Postgres via the low-level COPY protocol
 *     (an order of magnitude faster than row-by-row INSERTs) into an UNLOGGED
 *     staging table, in fixed-size batches.
 *  3. Periodically merging the staging batch into the real `products` table
 *     with a single set-based UPSERT (INSERT ... ON CONFLICT (wid) DO UPDATE),
 *     so the staging table never grows past one batch and duplicate WIDs
 *     within the same file resolve to "last row wins".
 *  4. Writing rejected rows (bad dates, missing WID, etc.) to a companion
 *     error CSV instead of failing the whole job.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CsvProcessingService {

    private static final int BATCH_SIZE = 25_000;

    @Value("${app.storage.base-dir}")
    private String baseDir;

    private final DataSource dataSource;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final UploadJobRepository uploadJobRepository;
    private final UploadJobService uploadJobService;

    public void process(String jobId) {
        UploadJob job = uploadJobRepository.findById(jobId).orElse(null);
        if (job == null) {
            log.error("Upload job {} not found - dropping message", jobId);
            return;
        }

        job.setStatus(UploadStatus.PROCESSING);
        job.setStartedAt(Instant.now());
        uploadJobRepository.save(job);

        long total = 0, inserted = 0, updated = 0, failed = 0;

        File errorFile = new File(baseDir + "/errors", jobId + "-errors.csv");

        try (Reader fileReader = new BufferedReader(new FileReader(job.getStoredFilePath()), 1 << 20);
             CSVReader csvReader = new CSVReader(fileReader);
             BufferedWriter errorWriter = new BufferedWriter(new FileWriter(errorFile))) {

            errorWriter.write("row_number,wid,ean,manufacturing_date,expiry_date,reason\n");

            String[] header = csvReader.readNext();
            Map<String, Integer> col = indexColumns(header);

            Connection rawConnection = dataSource.getConnection();
            rawConnection.setAutoCommit(true);
            CopyManager copyManager = rawConnection.unwrap(PGConnection.class).getCopyAPI();

            try {
                StringBuilder buffer = new StringBuilder(1 << 20);
                int bufferedRows = 0;
                String[] row;

                while ((row = csvReader.readNext()) != null) {
                    total++;

                    String wid = safeGet(row, col.get("WID"));
                    String ean = safeGet(row, col.get("EAN"));
                    String mfgRaw = safeGet(row, col.get("MANUFACTURING_DATE"));
                    String expRaw = safeGet(row, col.get("EXPIRY_DATE"));

                    String rejectReason = validate(wid, ean, mfgRaw, expRaw);
                    if (rejectReason != null) {
                        failed++;
                        errorWriter.write(total + "," + safe(wid) + "," + safe(ean) + "," + safe(mfgRaw) + "," + safe(expRaw) + "," + rejectReason + "\n");
                        continue;
                    }

                    LocalDate mfg = DateParseUtil.parse(mfgRaw);
                    LocalDate exp = DateParseUtil.parse(expRaw);

                    buffer.append(CsvUtil.escape(jobId)).append(',')
                          .append(CsvUtil.escape(wid.trim())).append(',')
                          .append(CsvUtil.escape(ean == null ? "" : ean.trim())).append(',')
                          .append(mfg).append(',')
                          .append(exp).append('\n');
                    bufferedRows++;

                    if (bufferedRows >= BATCH_SIZE) {
                        copyBatch(copyManager, buffer);
                        long[] mergeCounts = mergeStagingIntoProducts(jobId);
                        inserted += mergeCounts[0];
                        updated += mergeCounts[1];
                        bufferedRows = 0;

                        uploadJobService.updateProgress(jobId, UploadStatus.PROCESSING, total, inserted, updated, failed);
                    }
                }

                if (bufferedRows > 0) {
                    copyBatch(copyManager, buffer);
                    long[] mergeCounts = mergeStagingIntoProducts(jobId);
                    inserted += mergeCounts[0];
                    updated += mergeCounts[1];
                }
            } finally {
                rawConnection.close();
            }

        } catch (Exception ex) {
            log.error("Upload job {} failed", jobId, ex);
            job.setStatus(UploadStatus.FAILED);
            job.setErrorMessage(ex.getMessage());
            job.setCompletedAt(Instant.now());
            uploadJobRepository.save(job);
            uploadJobService.updateProgress(jobId, UploadStatus.FAILED, total, inserted, updated, failed);
            return;
        }

        job.setStatus(UploadStatus.COMPLETED);
        job.setTotalRows(total);
        job.setProcessedRows(total);
        job.setInsertedRows(inserted);
        job.setUpdatedRows(updated);
        job.setFailedRows(failed);
        job.setCompletedAt(Instant.now());
        if (failed > 0) {
            job.setErrorFilePath(errorFile.getAbsolutePath());
        }
        uploadJobRepository.save(job);
        uploadJobService.updateProgress(jobId, UploadStatus.COMPLETED, total, inserted, updated, failed);

        // Clean up the raw uploaded file now that it has been fully imported.
        new File(job.getStoredFilePath()).delete();

        log.info("Upload job {} completed: total={} inserted={} updated={} failed={}", jobId, total, inserted, updated, failed);
    }

    private void copyBatch(CopyManager copyManager, StringBuilder buffer) throws Exception {
        String sql = "COPY product_staging (job_id, wid, ean, manufacturing_date, expiry_date) FROM STDIN WITH (FORMAT csv)";
        copyManager.copyIn(sql, new StringReader(buffer.toString()));
        buffer.setLength(0);
    }

    /** Upserts the current staging batch into `products` and empties the staging table. */
    private long[] mergeStagingIntoProducts(String jobId) {
        return transactionTemplate.execute(status -> {
            // Resolve in-batch duplicate WIDs (last row in file order wins) before upserting.
            int affected = jdbcTemplate.update("""
                INSERT INTO products (wid, ean, manufacturing_date, expiry_date, created_at, updated_at)
                SELECT DISTINCT ON (wid) wid, ean, manufacturing_date::date, expiry_date::date, now(), now()
                FROM product_staging
                WHERE job_id = ?
                ORDER BY wid, ctid DESC
                ON CONFLICT (wid) DO UPDATE
                    SET ean = EXCLUDED.ean,
                        manufacturing_date = EXCLUDED.manufacturing_date,
                        expiry_date = EXCLUDED.expiry_date,
                        updated_at = now()
                """, jobId);

            // Approximation for the progress UI: created_at == updated_at only for rows this
            // statement just inserted (an update always leaves created_at at its original value).
            Long insertedCount = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM (
                    SELECT DISTINCT wid FROM product_staging WHERE job_id = ?
                ) s
                JOIN products p ON p.wid = s.wid
                WHERE p.created_at = p.updated_at
                """, Long.class, jobId);

            jdbcTemplate.update("DELETE FROM product_staging WHERE job_id = ?", jobId);

            long total = affected;
            long inserted = insertedCount != null ? insertedCount : 0;
            long updated = Math.max(0, total - inserted);
            return new long[]{inserted, updated};
        });
    }

   private Map<String, Integer> indexColumns(String[] header) {
        if (header == null) throw new IllegalArgumentException("CSV file is empty / missing header row");
        Map<String, Integer> map = new HashMap<>();
        for (int i = 0; i < header.length; i++) {
            map.put(normalizeHeader(header[i]), i);
        }
        for (String required : new String[]{"WID", "EAN", "MANUFACTURING_DATE", "EXPIRY_DATE"}) {
            if (!map.containsKey(required)) {
                throw new IllegalArgumentException("CSV header missing required column: " + required
                        + " (found columns: " + map.keySet() + ")");
            }
        }
        return map;
    }

    private String normalizeHeader(String raw) {
        String v = raw.replace("\uFEFF", "").trim();
        if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) {
            v = v.substring(1, v.length() - 1).trim();
        }
        return v.toUpperCase().replace(" ", "_");
    }

    private String safeGet(String[] row, Integer idx) {
        if (idx == null || idx >= row.length) return null;
        return row[idx];
    }

    private String safe(String v) {
        return v == null ? "" : v.replace(",", " ");
    }

    private String validate(String wid, String ean, String mfgRaw, String expRaw) {
        if (wid == null || wid.trim().isEmpty()) return "MISSING_WID";
        if (ean == null || ean.trim().isEmpty()) return "MISSING_EAN";
        LocalDate mfg = DateParseUtil.parse(mfgRaw);
        LocalDate exp = DateParseUtil.parse(expRaw);
        if (mfg == null) return "INVALID_MANUFACTURING_DATE";
        if (exp == null) return "INVALID_EXPIRY_DATE";
        if (exp.isBefore(mfg)) return "EXPIRY_BEFORE_MANUFACTURING";
        return null;
    }
}
