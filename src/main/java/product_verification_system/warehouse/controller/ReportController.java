package product_verification_system.warehouse.controller;

import product_verification_system.warehouse.dto.ReportPageResponse;
import product_verification_system.warehouse.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.PrintWriter;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    /** Fast paginated view for on-screen browsing. */
    @GetMapping("/verifications")
    public ResponseEntity<ReportPageResponse> getReport(
            @RequestParam String startDate,
            @RequestParam String endDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {

        LocalDate start = LocalDate.parse(startDate, DateTimeFormatter.ISO_LOCAL_DATE);
        LocalDate end = LocalDate.parse(endDate, DateTimeFormatter.ISO_LOCAL_DATE);
        return ResponseEntity.ok(reportService.getPage(start, end, page, size));
    }

    /** Full-range CSV export, streamed so it stays fast/memory-safe even for huge date ranges. */
    @GetMapping(value = "/verifications/export", produces = "text/csv")
    public void exportReport(
            @RequestParam String startDate,
            @RequestParam String endDate,
            jakarta.servlet.http.HttpServletResponse response) throws Exception {

        LocalDate start = LocalDate.parse(startDate, DateTimeFormatter.ISO_LOCAL_DATE);
        LocalDate end = LocalDate.parse(endDate, DateTimeFormatter.ISO_LOCAL_DATE);

        response.setContentType("text/csv");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"verification-report-" + startDate + "-to-" + endDate + ".csv\"");

        try (PrintWriter writer = response.getWriter()) {
            reportService.streamCsv(start, end, writer);
        }
    }
}
