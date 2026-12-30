package com.biolog.biologserver.storage.service;

import com.biolog.biologserver.storage.config.CdnStorageProperties;
import com.biolog.biologserver.storage.config.S3StorageProperties;

import org.springframework.stereotype.Component;

import java.net.URI;

@Component
public class SavedImageUrlFactory {
    private final String cdnBaseUrl;
    private final String objectKeyPrefix;

    public SavedImageUrlFactory(CdnStorageProperties cdnProperties, S3StorageProperties s3Properties) {
        this.cdnBaseUrl = stripTrailingSlash(cdnProperties.baseUrl().toString());
        this.objectKeyPrefix = s3Properties.pathPrefix() + "/";
    }

    public URI create(String objectKey) {
        if (objectKey == null || !objectKey.startsWith(objectKeyPrefix)) {
            throw new IllegalArgumentException("Saved image key does not belong to the configured storage environment.");
        }
        String relativeKey = objectKey.substring(objectKeyPrefix.length());
        if (relativeKey.isBlank()) {
            throw new IllegalArgumentException("Saved image key must include a path below the environment prefix.");
        }
        return URI.create("%s/%s".formatted(cdnBaseUrl, relativeKey));
    }

    private static String stripTrailingSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
