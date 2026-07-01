package product_verification_system.warehouse.controller;

import product_verification_system.warehouse.dto.VerificationResponse;
import product_verification_system.warehouse.entity.VerificationLog;
import product_verification_system.warehouse.repository.VerificationLogRepository;
import product_verification_system.warehouse.service.ValidationService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;

@RestController
@RequestMapping("/api/validate")
@RequiredArgsConstructor
public class ValidationController {

    private final ValidationService validationService;
    private final VerificationLogRepository verificationLogRepository;

    /**
     * Single endpoint used by the handheld/mobile scanner page:
     * scan WID (barcode) + optionally attach a photo -> instant EAN/date lookup + audit log.
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<VerificationResponse> validate(
            @RequestParam("wid") String wid,
            @RequestParam(value = "photo", required = false) MultipartFile photo,
            Authentication auth) throws Exception {
        VerificationResponse response = validationService.verify(wid, auth.getName(), photo);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/photo/{logId}")
    public ResponseEntity<FileSystemResource> photo(@PathVariable Long logId) {
        VerificationLog log = verificationLogRepository.findById(logId).orElseThrow();
        if (log.getPhotoPath() == null) return ResponseEntity.notFound().build();
        File file = new File(log.getPhotoPath());
        if (!file.exists()) return ResponseEntity.notFound().build();
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).body(new FileSystemResource(file));
    }
}
