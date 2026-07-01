package product_verification_system.warehouse.dto;

import java.util.List;

public record ReportPageResponse(
        List<ReportRow> rows,
        long totalElements,
        int totalPages,
        int page,
        int size
) {}
