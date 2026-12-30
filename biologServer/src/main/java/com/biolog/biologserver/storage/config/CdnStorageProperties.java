package com.biolog.biologserver.storage.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;

@ConfigurationProperties("app.storage.cdn")
public record CdnStorageProperties(URI baseUrl) {
    public CdnStorageProperties {
        if (baseUrl == null
                || !"https".equalsIgnoreCase(baseUrl.getScheme())
                || baseUrl.getHost() == null
                || baseUrl.getQuery() != null
                || baseUrl.getFragment() != null
                || !(baseUrl.getPath().isEmpty() || "/".equals(baseUrl.getPath()))) {
            throw new IllegalArgumentException("CDN base URL must be an HTTPS origin without a path, query, or fragment.");
        }
    }
}
