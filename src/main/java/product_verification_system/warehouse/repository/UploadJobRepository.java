package product_verification_system.warehouse.repository;

import product_verification_system.warehouse.entity.UploadJob;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UploadJobRepository extends JpaRepository<UploadJob, String> {
}
