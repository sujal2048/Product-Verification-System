package product_verification_system.warehouse.service;

import product_verification_system.warehouse.dto.ProductResponse;
import product_verification_system.warehouse.entity.Product;
import product_verification_system.warehouse.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;

/**
 * Cache-aside layer in front of the products table so that WID lookups on the
 * warehouse floor stay in the single-digit-millisecond range no matter how many
 * rows are in Postgres. A miss falls back to the DB (which is also fast thanks
 * to the WID primary-key index) and the result is cached for subsequent scans.
 */
@Service
@RequiredArgsConstructor
public class ProductCacheService {

    private static final String CACHE_PREFIX = "product:wid:";
    private static final Duration TTL = Duration.ofHours(12);

    private final ProductRepository productRepository;
    private final RedisTemplate<String, Object> redisTemplate;

    public ProductResponse lookup(String wid) {
        String key = CACHE_PREFIX + wid;

        ProductResponse cached = (ProductResponse) redisTemplate.opsForValue().get(key);
        if (cached != null) {
            return cached;
        }

        Optional<Product> productOpt = productRepository.findByWid(wid);
        ProductResponse response = productOpt
                .map(p -> new ProductResponse(p.getWid(), p.getEan(), p.getManufacturingDate(), p.getExpiryDate(), true))
                .orElse(new ProductResponse(wid, null, null, null, false));

        // Cache both hits and "not found" results (short TTL for misses guards against
        // hammering Postgres if an invalid/typo'd WID gets scanned repeatedly).
        Duration ttl = productOpt.isPresent() ? TTL : Duration.ofMinutes(5);
        redisTemplate.opsForValue().set(key, response, ttl);

        return response;
    }

    public void evict(String wid) {
        redisTemplate.delete(CACHE_PREFIX + wid);
    }
}
