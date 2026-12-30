package com.biolog.biologserver.storage.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.storage.s3")
public record S3StorageProperties(
        String bucket,
        String region,
        String pathPrefix
) {
}
