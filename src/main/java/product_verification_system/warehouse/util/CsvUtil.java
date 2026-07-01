package product_verification_system.warehouse.util;

public final class CsvUtil {
    private CsvUtil() {}

    /** Escapes a single value for a COPY ... WITH (FORMAT csv) STDIN stream. */
    public static String escape(String value) {
        if (value == null) return "";
        String v = value.replace("\"", "\"\"");
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            return "\"" + v + "\"";
        }
        return v;
    }
}
