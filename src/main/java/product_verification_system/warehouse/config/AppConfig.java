package product_verification_system.warehouse.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.File;

@Configuration
public class AppConfig {

    @Value("${app.storage.base-dir}")
    private String baseDir;

    @Bean
    public String storageBaseDir() {
        for (String sub : new String[]{"uploads", "staging", "errors", "photos", "reports"}) {
            new File(baseDir, sub).mkdirs();
        }
        return baseDir;
    }
}
