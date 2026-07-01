package product_verification_system.warehouse.repository;

import product_verification_system.warehouse.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, String> {
    Optional<Product> findByWid(String wid);
}
