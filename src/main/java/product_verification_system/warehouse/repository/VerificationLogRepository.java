package product_verification_system.warehouse.repository;

import product_verification_system.warehouse.entity.VerificationLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;

public interface VerificationLogRepository extends JpaRepository<VerificationLog, Long> {

    Page<VerificationLog> findByVerifiedAtBetweenOrderByVerifiedAtDesc(
            Instant start, Instant end, Pageable pageable);

    long countByVerifiedAtBetween(Instant start, Instant end);
}
