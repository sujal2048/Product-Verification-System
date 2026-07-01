package product_verification_system.warehouse.service;

import product_verification_system.warehouse.config.RabbitMQConfig;
import product_verification_system.warehouse.dto.UploadJobMessage;
import product_verification_system.warehouse.dto.UploadJobResponse;
import product_verification_system.warehouse.entity.UploadJob;
import product_verification_system.warehouse.entity.UploadStatus;
import product_verification_system.warehouse.repository.UploadJobRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;

/**
 * Accepts the incoming CSV, persists it to disk, records a job row, and hands
 * off the heavy lifting to a RabbitMQ worker so the HTTP request returns
 * instantly regardless of file size (millions of rows).
 */
@Service
@RequiredArgsConstructor
public class UploadJobService {

    @Value("${app.storage.base-dir}")
    private String baseDir;

    private final UploadJobRepository uploadJobRepository;
    private final RabbitTemplate rabbitTemplate;
    private final RedisTemplate<String, Object> redisTemplate;

    public String acceptUpload(MultipartFile file, String uploadedBy) throws IOException {
        String jobId = UUID.randomUUID().toString();
        File dest = new File(baseDir + "/staging", jobId + ".csv");
        file.transferTo(dest);

        UploadJob job = UploadJob.builder()
                .jobId(jobId)
                .originalFilename(file.getOriginalFilename())
                .storedFilePath(dest.getAbsolutePath())
                .status(UploadStatus.PENDING)
                .uploadedBy(uploadedBy)
                .createdAt(Instant.now())
                .build();
        uploadJobRepository.save(job);

        initProgress(jobId);

        rabbitTemplate.convertAndSend(
                RabbitMQConfig.UPLOAD_EXCHANGE,
                RabbitMQConfig.UPLOAD_ROUTING_KEY,
                new UploadJobMessage(jobId)
        );

        return jobId;
    }

    public UploadJobResponse getStatus(String jobId) {
        // Fast path: live counters from Redis while the job is still running.
        Map<Object, Object> progress = redisTemplate.opsForHash().entries(progressKey(jobId));
        UploadJob job = uploadJobRepository.findById(jobId)
                .orElseThrow(() -> new NoSuchElementException("Unknown job id: " + jobId));

        if (!progress.isEmpty()) {
            return new UploadJobResponse(
                    jobId,
                    UploadStatus.valueOf((String) progress.getOrDefault("status", job.getStatus().name())),
                    Long.parseLong(progress.getOrDefault("total", job.getTotalRows()).toString()),
                    Long.parseLong(progress.getOrDefault("processed", job.getProcessedRows()).toString()),
                    Long.parseLong(progress.getOrDefault("inserted", job.getInsertedRows()).toString()),
                    Long.parseLong(progress.getOrDefault("updated", job.getUpdatedRows()).toString()),
                    Long.parseLong(progress.getOrDefault("failed", job.getFailedRows()).toString()),
                    job.getErrorFilePath() != null ? "/api/admin/products/upload/" + jobId + "/errors" : null,
                    job.getErrorMessage()
            );
        }

        return new UploadJobResponse(
                jobId, job.getStatus(), job.getTotalRows(), job.getProcessedRows(),
                job.getInsertedRows(), job.getUpdatedRows(), job.getFailedRows(),
                job.getErrorFilePath() != null ? "/api/admin/products/upload/" + jobId + "/errors" : null,
                job.getErrorMessage()
        );
    }

    public UploadJob getJobOrThrow(String jobId) {
        return uploadJobRepository.findById(jobId)
                .orElseThrow(() -> new NoSuchElementException("Unknown job id: " + jobId));
    }

    // ---- Redis progress helpers (used by CsvProcessingService for cheap, frequent updates) ----

    private String progressKey(String jobId) {
        return "upload:progress:" + jobId;
    }

    public void initProgress(String jobId) {
        Map<String, String> map = new HashMap<>();
        map.put("status", UploadStatus.PENDING.name());
        map.put("total", "0");
        map.put("processed", "0");
        map.put("inserted", "0");
        map.put("updated", "0");
        map.put("failed", "0");
        redisTemplate.opsForHash().putAll(progressKey(jobId), map);
        redisTemplate.expire(progressKey(jobId), java.time.Duration.ofDays(2));
    }

    public void updateProgress(String jobId, UploadStatus status, long processed, long inserted, long updated, long failed) {
        Map<String, String> map = new HashMap<>();
        map.put("status", status.name());
        map.put("processed", String.valueOf(processed));
        map.put("inserted", String.valueOf(inserted));
        map.put("updated", String.valueOf(updated));
        map.put("failed", String.valueOf(failed));
        redisTemplate.opsForHash().putAll(progressKey(jobId), map);
    }

    public void clearProgress(String jobId) {
        redisTemplate.delete(progressKey(jobId));
    }
}
