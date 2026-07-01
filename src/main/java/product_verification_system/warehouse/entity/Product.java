package product_verification_system.warehouse.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.Instant;

/**
 * WID (Warehouse ID) is the primary key - one row per physical item.
 * A single EAN (product type) can map to many WIDs.
 * Indexed on EAN for lookups/reporting, WID is PK so it is already indexed/unique.
 */
@Entity
@Table(name = "products", indexes = {
        @Index(name = "idx_products_ean", columnList = "ean")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Product {

    @Id
    @Column(name = "wid", length = 64, nullable = false, updatable = false)
    private String wid;

    @Column(name = "ean", length = 32, nullable = false)
    private String ean;

    @Column(name = "manufacturing_date", nullable = false)
    private LocalDate manufacturingDate;

    @Column(name = "expiry_date", nullable = false)
    private LocalDate expiryDate;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;
}
