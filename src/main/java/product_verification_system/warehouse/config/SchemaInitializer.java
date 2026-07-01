package product_verification_system.warehouse.config;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates the UNLOGGED staging table used by the bulk CSV import pipeline
 * (unlogged = no WAL overhead => much faster COPY, data is transient anyway)
 * and seeds a default admin user on first boot.
 */
@Component
@RequiredArgsConstructor
@Order(1)
public class SchemaInitializer implements CommandLineRunner {

    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        jdbcTemplate.execute("""
            CREATE UNLOGGED TABLE IF NOT EXISTS product_staging (
                job_id VARCHAR(36) NOT NULL,
                wid VARCHAR(64) NOT NULL,
                ean VARCHAR(32),
                manufacturing_date VARCHAR(32),
                expiry_date VARCHAR(32)
            )
        """);
        jdbcTemplate.execute("""
            CREATE INDEX IF NOT EXISTS idx_product_staging_job_id ON product_staging(job_id)
        """);

        // Default admin (created only if no users exist yet)
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM app_users", Integer.class);
        if (count != null && count == 0) {
            jdbcTemplate.update(
                "INSERT INTO app_users (username, password, role, enabled) VALUES (?, ?, ?, true)",
                "admin", passwordEncoder.encode("Admin@123"), "ADMIN"
            );
            jdbcTemplate.update(
                "INSERT INTO app_users (username, password, role, enabled) VALUES (?, ?, ?, true)",
                "operator1", passwordEncoder.encode("Operator@123"), "OPERATOR"
            );
        }
    }
}
