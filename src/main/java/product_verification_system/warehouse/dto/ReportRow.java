package product_verification_system.warehouse.dto;

import java.time.Instant;

public record ReportRow(
        Long id,
        String wid,
        String ean,
        java.time.LocalDate manufacturingDate,
        java.time.LocalDate expiryDate,
        String operatorUsername,
        Instant verifiedAt,
        boolean found,
        String photoUrl
) {}
