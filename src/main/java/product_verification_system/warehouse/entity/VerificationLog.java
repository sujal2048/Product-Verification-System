package product_verification_system.warehouse.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * One row per verification event on the floor.
 * verified_at is indexed (with operator) to keep date-range reporting fast
 * as the table grows into the tens/hundreds of millions of rows.
 */
@Entity
@Table(name = "verification_logs", indexes = {
        @Index(name = "idx_verification_verified_at", columnList = "verified_at"),
        @Index(name = "idx_verification_wid", columnList = "wid")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class VerificationLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "wid", length = 64, nullable = false)
    private String wid;

    @Column(name = "ean", length = 32)
    private String ean;

    @Column(name = "manufacturing_date")
    private java.time.LocalDate manufacturingDate;

    @Column(name = "expiry_date")
    private java.time.LocalDate expiryDate;

    @Column(name = "operator_username", length = 60, nullable = false)
    private String operatorUsername;

    @Column(name = "verified_at", nullable = false)
    private Instant verifiedAt;

    @Column(name = "photo_path", length = 255)
    private String photoPath;

    @Column(name = "found", nullable = false)
    private boolean found; // whether the WID actually existed in the products table
}
