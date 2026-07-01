package product_verification_system.warehouse.service;

import product_verification_system.warehouse.dto.ProductResponse;
import product_verification_system.warehouse.dto.VerificationResponse;
import product_verification_system.warehouse.entity.VerificationLog;
import product_verification_system.warehouse.repository.VerificationLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.util.UUID;

/**
 * Handles a single "operator scans a WID on the floor" event:
 *  1. Redis-cached lookup of the product's expected EAN / dates (sub-ms).
 *  2. Optional photo capture, stored to disk.
 *  3. An audit row is written for every scan (found or not) so QA reporting
 *     is complete.
 */
@Service
@RequiredArgsConstructor
public class ValidationService {

    private final ProductCacheService productCacheService;
    private final VerificationLogRepository verificationLogRepository;

    private static final String PHOTO_DIR_PROP = "app.storage.base-dir";

    private final org.springframework.core.env.Environment env;

    public VerificationResponse verify(String wid, String operatorUsername, MultipartFile photo) throws IOException {
        ProductResponse product = productCacheService.lookup(wid);

        String photoPath = null;
        if (photo != null && !photo.isEmpty()) {
            String baseDir = env.getProperty(PHOTO_DIR_PROP);
            String filename = UUID.randomUUID() + "_" + sanitize(photo.getOriginalFilename());
            File dest = new File(baseDir + "/photos", filename);
            photo.transferTo(dest);
            photoPath = dest.getAbsolutePath();
        }

        VerificationLog logEntry = VerificationLog.builder()
                .wid(wid)
                .ean(product.ean())
                .manufacturingDate(product.manufacturingDate())
                .expiryDate(product.expiryDate())
                .operatorUsername(operatorUsername)
                .verifiedAt(Instant.now())
                .photoPath(photoPath)
                .found(product.found())
                .build();
        logEntry = verificationLogRepository.save(logEntry);

        return new VerificationResponse(
                logEntry.getId(), wid, product.ean(), product.manufacturingDate(), product.expiryDate(),
                product.found(), logEntry.getVerifiedAt(),
                photoPath != null ? "/api/validate/photo/" + logEntry.getId() : null
        );
    }

    private String sanitize(String name) {
        if (name == null) return "photo.jpg";
        return name.replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
