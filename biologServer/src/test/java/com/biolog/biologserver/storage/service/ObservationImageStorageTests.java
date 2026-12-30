package com.biolog.biologserver.storage.service;

import com.biolog.biologserver.storage.config.CdnStorageProperties;
import com.biolog.biologserver.storage.config.S3StorageProperties;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.s3.model.CopyObjectRequest;
import software.amazon.awssdk.services.s3.S3Client;

import java.net.URI;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class ObservationImageStorageTests {
    @Test
    void createsCdnUrlForSavedObjectKey() {
        S3Client s3Client = mock(S3Client.class);
        S3StorageProperties properties = new S3StorageProperties(
                "observation-images",
                "us-east-1",
                "development"
        );
        ObservationImageStorage storage = storage(s3Client, properties);
        String objectKey = "development/observations/7/observation-id/saved.jpg";

        URI actualUrl = storage.createSavedImageReadUrl(objectKey);

        assertEquals(URI.create("https://images.test/observations/7/observation-id/saved.jpg"), actualUrl);
        verifyNoInteractions(s3Client);
    }

    @Test
    void prefixesObservationObjectWithEnvironmentPath() {
        S3Client s3Client = mock(S3Client.class);
        S3StorageProperties properties = new S3StorageProperties(
                "observation-images",
                "us-east-1",
                "production"
        );
        ObservationImageStorage storage = storage(s3Client, properties);
        UUID observationId = UUID.fromString("fb6b78de-96b8-49fd-8821-eed7ff6d600a");

        String targetKey = storage.copyToObservation("pending/7/existing.jpg", 7, observationId);

        ArgumentCaptor<CopyObjectRequest> requestCaptor = ArgumentCaptor.forClass(CopyObjectRequest.class);
        verify(s3Client).copyObject(requestCaptor.capture());
        CopyObjectRequest request = requestCaptor.getValue();
        assertEquals("pending/7/existing.jpg", request.sourceKey());
        assertEquals(targetKey, request.destinationKey());
        assertTrue(targetKey.startsWith("production/observations/7/%s/".formatted(observationId)));
        assertTrue(targetKey.endsWith(".jpg"));
    }

    private ObservationImageStorage storage(
            S3Client s3Client,
            S3StorageProperties properties
    ) {
        SavedImageUrlFactory urlFactory = new SavedImageUrlFactory(
                new CdnStorageProperties(URI.create("https://images.test")),
                properties
        );
        return new ObservationImageStorage(s3Client, properties, urlFactory);
    }
}
