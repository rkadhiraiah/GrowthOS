package com.growthos.shared.web;

import com.growthos.shared.config.GrowthOsProperties;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/health")
public class SystemHealthController {

    private final GrowthOsProperties properties;
    private final Environment environment;

    public SystemHealthController(GrowthOsProperties properties, Environment environment) {
        this.properties = properties;
        this.environment = environment;
    }

    @GetMapping
    public ResponseEntity<HealthResponse> health() {
        List<String> profiles = List.of(environment.getActiveProfiles());
        HealthResponse response = new HealthResponse(
                "UP",
                "growthos-backend",
                properties.version(),
                profiles.isEmpty() ? List.of("default") : profiles,
                properties.aiEnabled(),
                Map.of(
                        "whatsapp", properties.whatsappAdapter(),
                        "metaAds", properties.metaAdsAdapter(),
                        "social", properties.socialAdapter(),
                        "ai", properties.aiProvider()
                ),
                Instant.now()
        );
        return ResponseEntity.ok(response);
    }

    public record HealthResponse(
            String status,
            String service,
            String version,
            List<String> activeProfiles,
            boolean aiEnabled,
            Map<String, String> adapters,
            Instant timestamp
    ) {
    }
}
