package product_verification_system.warehouse.listener;

import product_verification_system.warehouse.config.RabbitMQConfig;
import product_verification_system.warehouse.dto.UploadJobMessage;
import product_verification_system.warehouse.service.CsvProcessingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Consumes upload jobs off RabbitMQ. Running this out-of-band (rather than
 * processing the CSV inline in the HTTP request) is what lets the upload
 * endpoint return in milliseconds even for multi-GB files, and lets us scale
 * horizontally by adding more app instances / listener concurrency.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UploadJobListener {

    private final CsvProcessingService csvProcessingService;

    @RabbitListener(queues = RabbitMQConfig.UPLOAD_QUEUE, concurrency = "2-4")
    public void onMessage(UploadJobMessage message) {
        log.info("Picked up upload job {}", message.jobId());
        csvProcessingService.process(message.jobId());
    }
}
