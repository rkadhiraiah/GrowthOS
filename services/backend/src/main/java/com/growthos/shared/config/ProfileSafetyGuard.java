package com.growthos.shared.config;

import jakarta.annotation.PostConstruct;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Set;

/**
 * Fail-fast guard preventing development auth or mock external adapters from running
 * under the production profile (NFR-001, NFR-009).
 */
@Component
public class ProfileSafetyGuard {

    private static final Set<String> MOCK_VALUES = Set.of("mock", "stub", "dev");

    private final Environment environment;
    private final GrowthOsProperties properties;

    public ProfileSafetyGuard(Environment environment, GrowthOsProperties properties) {
        this.environment = environment;
        this.properties = properties;
    }

    @PostConstruct
    public void validate() {
        boolean isProd = Arrays.asList(environment.getActiveProfiles()).contains("prod");
        if (!isProd) {
            return;
        }
        if (properties.devAuthEnabled()) {
            throw new IllegalStateException("dev-auth-enabled must be false when 'prod' profile is active.");
        }
        if (isMock(properties.whatsappAdapter()) || isMock(properties.metaAdsAdapter()) || isMock(properties.socialAdapter())) {
            throw new IllegalStateException("Mock external adapters are forbidden when 'prod' profile is active.");
        }
    }

    private boolean isMock(String value) {
        return value != null && MOCK_VALUES.contains(value.trim().toLowerCase());
    }
}
