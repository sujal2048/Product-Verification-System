package product_verification_system.warehouse.dto;

import java.time.Instant;

public record VerificationResponse(
        Long logId,
        String wid,
        String ean,
        java.time.LocalDate manufacturingDate,
        java.time.LocalDate expiryDate,
        boolean found,
        Instant verifiedAt,
        String photoUrl
) {}
