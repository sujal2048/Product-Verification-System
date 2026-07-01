package product_verification_system.warehouse.dto;

import java.time.LocalDate;

public record ProductResponse(
        String wid,
        String ean,
        LocalDate manufacturingDate,
        LocalDate expiryDate,
        boolean found
) {}
