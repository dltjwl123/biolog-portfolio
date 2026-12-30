package com.biolog.biologserver.identification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "plantnet.api")
public record PlantNetProperties(
        String baseUrl,
        String key,
        String project,
        int resultCount
) {
    public boolean hasApiKey() {
        return key != null && !key.isBlank();
    }
}
