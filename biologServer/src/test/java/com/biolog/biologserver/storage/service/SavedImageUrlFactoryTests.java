package com.biolog.biologserver.storage.service;

import com.biolog.biologserver.storage.config.CdnStorageProperties;
import com.biolog.biologserver.storage.config.S3StorageProperties;

import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SavedImageUrlFactoryTests {
    private final SavedImageUrlFactory factory = new SavedImageUrlFactory(
            new CdnStorageProperties(URI.create("https://images.example.org/")),
            new S3StorageProperties(
                    "images",
                    "us-east-1",
                    "development"
            )
    );

    @Test
    void removesEnvironmentPrefixExactlyOnce() {
        URI url = factory.create("development/observations/7/photo.jpg");

        assertThat(url).isEqualTo(URI.create("https://images.example.org/observations/7/photo.jpg"));
    }

    @Test
    void rejectsKeyFromAnotherEnvironment() {
        assertThatThrownBy(() -> factory.create("production/observations/7/photo.jpg"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("configured storage environment");
    }

    @Test
    void requiresHttpsOriginWithoutPath() {
        assertThatThrownBy(() -> new CdnStorageProperties(URI.create("http://images.test/path")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("HTTPS origin");
    }
}
