package com.biolog.biologserver.storage.service;

import com.biolog.biologserver.storage.config.S3StorageProperties;

import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.model.CopyObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.MetadataDirective;
import software.amazon.awssdk.services.s3.model.TaggingDirective;
import software.amazon.awssdk.services.s3.S3Client;

import java.net.URI;
import java.util.UUID;

@Service
public class ObservationImageStorage {
    private final S3Client s3Client;
    private final S3StorageProperties properties;
    private final SavedImageUrlFactory savedImageUrlFactory;

    public ObservationImageStorage(
            S3Client s3Client,
            S3StorageProperties properties,
            SavedImageUrlFactory savedImageUrlFactory
    ) {
        this.s3Client = s3Client;
        this.properties = properties;
        this.savedImageUrlFactory = savedImageUrlFactory;
    }

    public URI createSavedImageReadUrl(String objectKey) {
        return savedImageUrlFactory.create(objectKey);
    }

    public String copyToObservation(String pendingKey, Integer userId, UUID observationId) {
        String targetKey = objectKey(
                "observations/%d/%s/%s.jpg".formatted(userId, observationId, UUID.randomUUID())
        );
        s3Client.copyObject(CopyObjectRequest.builder()
                .destinationBucket(properties.bucket())
                .destinationKey(targetKey)
                .sourceBucket(properties.bucket())
                .sourceKey(pendingKey)
                .contentType("image/jpeg")
                .metadataDirective(MetadataDirective.REPLACE)
                .tagging("status=saved")
                .taggingDirective(TaggingDirective.REPLACE)
                .build());
        return targetKey;
    }

    public void deleteQuietly(String key) {
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(properties.bucket()).key(key).build());
        } catch (RuntimeException ignored) {
            // 원래 예외를 가리지 않도록 정리 실패는 별도 복구 대상으로 남깁니다.
        }
    }

    private String objectKey(String relativeKey) {
        return "%s/%s".formatted(properties.pathPrefix(), relativeKey);
    }

}
