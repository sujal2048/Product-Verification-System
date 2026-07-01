package product_verification_system.warehouse.dto;

import product_verification_system.warehouse.entity.UploadStatus;

public record UploadJobResponse(
        String jobId,
        UploadStatus status,
        long totalRows,
        long processedRows,
        long insertedRows,
        long updatedRows,
        long failedRows,
        String errorFileUrl,
        String errorMessage
) {}
