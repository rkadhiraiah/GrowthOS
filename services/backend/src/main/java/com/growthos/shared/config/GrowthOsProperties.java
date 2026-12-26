package com.growthos.shared.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "growthos")
public record GrowthOsProperties(
        String version,
        boolean aiEnabled,
        String aiProvider,
        String whatsappAdapter,
        String metaAdsAdapter,
        String socialAdapter,
        boolean devAuthEnabled,
        Cors cors
) {
    public record Cors(List<String> allowedOrigins) {
        public Cors {
            allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
        }
    }
}
