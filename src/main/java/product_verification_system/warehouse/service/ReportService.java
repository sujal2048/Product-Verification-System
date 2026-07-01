package product_verification_system.warehouse.service;

import product_verification_system.warehouse.dto.ReportPageResponse;
import product_verification_system.warehouse.dto.ReportRow;
import product_verification_system.warehouse.entity.VerificationLog;
import product_verification_system.warehouse.repository.VerificationLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.PrintWriter;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

/**
 * Two ways to consume verification history, both relying on the composite
 * index on verified_at so the query stays fast even with tens of millions
 * of rows and a report window spanning months:
 *   - getPage(): fast paginated view for the on-screen report (what the QA
 *     manager actually scrolls through).
 *   - streamCsv(): a server-side-cursor export for "give me everything in
 *     this range as a file", which never materializes the whole result set
 *     in memory.
 */
@Service
@RequiredArgsConstructor
public class ReportService {

    private final VerificationLogRepository verificationLogRepository;
    private final JdbcTemplate jdbcTemplate;

    public ReportPageResponse getPage(LocalDate startDate, LocalDate endDate, int page, int size) {
        Instant start = startDate.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant end = endDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

        Page<VerificationLog> result = verificationLogRepository
                .findByVerifiedAtBetweenOrderByVerifiedAtDesc(start, end, PageRequest.of(page, size));

        List<ReportRow> rows = result.getContent().stream()
                .map(v -> new ReportRow(
                        v.getId(), v.getWid(), v.getEan(), v.getManufacturingDate(), v.getExpiryDate(),
                        v.getOperatorUsername(), v.getVerifiedAt(), v.isFound(),
                        v.getPhotoPath() != null ? "/api/validate/photo/" + v.getId() : null))
                .toList();

        return new ReportPageResponse(rows, result.getTotalElements(), result.getTotalPages(), page, size);
    }

    /** Streams every matching row directly to the HTTP response as CSV using a DB-side cursor. */
    @Transactional(readOnly = true)
    public void streamCsv(LocalDate startDate, LocalDate endDate, PrintWriter writer) {
        Instant start = startDate.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant end = endDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

        writer.println("id,wid,ean,manufacturing_date,expiry_date,operator,verified_at,found");

        jdbcTemplate.setFetchSize(1000); // stream from Postgres instead of buffering the whole result set
        jdbcTemplate.query(
                "SELECT id, wid, ean, manufacturing_date, expiry_date, operator_username, verified_at, found " +
                "FROM verification_logs WHERE verified_at >= ? AND verified_at < ? ORDER BY verified_at",
                ps -> {
                    ps.setTimestamp(1, Timestamp.from(start));
                    ps.setTimestamp(2, Timestamp.from(end));
                },
                (java.sql.ResultSet rs) -> {
                    writer.println(toCsvLine(rs));
                }
        );
        jdbcTemplate.setFetchSize(0);
    }

    private String toCsvLine(ResultSet rs) throws java.sql.SQLException {
        return rs.getLong("id") + "," +
                rs.getString("wid") + "," +
                nullSafe(rs.getString("ean")) + "," +
                nullSafe(rs.getString("manufacturing_date")) + "," +
                nullSafe(rs.getString("expiry_date")) + "," +
                rs.getString("operator_username") + "," +
                rs.getTimestamp("verified_at").toInstant() + "," +
                rs.getBoolean("found");
    }

    private String nullSafe(String v) {
        return v == null ? "" : v;
    }
}
