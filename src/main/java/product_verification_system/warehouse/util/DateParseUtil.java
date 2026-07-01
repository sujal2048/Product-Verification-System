package product_verification_system.warehouse.util;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

public final class DateParseUtil {

    private static final List<DateTimeFormatter> FORMATTERS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,          // 2026-07-01
            DateTimeFormatter.ofPattern("dd-MM-yyyy"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ofPattern("MM/dd/yyyy"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd")
    );

    private DateParseUtil() {}

    public static LocalDate parse(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String value = raw.trim();
        for (DateTimeFormatter f : FORMATTERS) {
            try {
                return LocalDate.parse(value, f);
            } catch (Exception ignored) {
                // try next
            }
        }
        return null;
    }
}
