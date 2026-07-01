package product_verification_system.warehouse.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Tracks a single bulk-CSV-upload job so the client can poll progress
 * instead of holding an HTTP connection open for a multi-million-row import.
 */
@Entity
@Table(name = "upload_jobs")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class UploadJob {

    @Id
    @Column(length = 36)
    private String jobId;

    @Column(nullable = false)
    private String originalFilename;

    @Column(nullable = false)
    private String storedFilePath;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UploadStatus status;

    private long totalRows;
    private long processedRows;
    private long insertedRows;
    private long updatedRows;
    private long failedRows;

    private String errorFilePath;

    @Column(nullable = false)
    private String uploadedBy;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant startedAt;
    private Instant completedAt;

    private String errorMessage;
}
