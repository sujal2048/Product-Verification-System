package product_verification_system.warehouse.controller;

import product_verification_system.warehouse.dto.UploadJobResponse;
import product_verification_system.warehouse.entity.UploadJob;
import product_verification_system.warehouse.service.UploadJobService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;

@RestController
@RequestMapping("/api/admin/products/upload")
@RequiredArgsConstructor
public class AdminUploadController {

    private final UploadJobService uploadJobService;

    /** Kicks off an async bulk import. Returns immediately with a job id to poll, no matter the file size. */
    @PostMapping
    public ResponseEntity<?> upload(@RequestParam("file") MultipartFile file, Authentication auth) throws Exception {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body("File is empty");
        }
        String jobId = uploadJobService.acceptUpload(file, auth.getName());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(new JobIdResponse(jobId));
    }

    public record JobIdResponse(String jobId) {}

    @GetMapping("/{jobId}/status")
    public ResponseEntity<UploadJobResponse> status(@PathVariable String jobId) {
        return ResponseEntity.ok(uploadJobService.getStatus(jobId));
    }

    @GetMapping("/{jobId}/errors")
    public ResponseEntity<FileSystemResource> errors(@PathVariable String jobId) {
        UploadJob job = uploadJobService.getJobOrThrow(jobId);
        if (job.getErrorFilePath() == null) {
            return ResponseEntity.notFound().build();
        }
        File file = new File(job.getErrorFilePath());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + jobId + "-errors.csv\"")
                .body(new FileSystemResource(file));
    }
}
