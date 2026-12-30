package com.biolog.biologserver.storage.service;

import com.biolog.biologserver.storage.config.S3StorageProperties;

import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.S3Client;

import java.net.URI;

@Service
public class ProfilePhotoStorage {
    private final S3Client s3Client;
    private final S3StorageProperties properties;
    private final SavedImageUrlFactory savedImageUrlFactory;

    public ProfilePhotoStorage(
            S3Client s3Client,
            S3StorageProperties properties,
            SavedImageUrlFactory savedImageUrlFactory
    ) {
        this.s3Client = s3Client;
        this.properties = properties;
        this.savedImageUrlFactory = savedImageUrlFactory;
    }

    public URI createSavedImageReadUrl(String key) {
        return savedImageUrlFactory.create(key);
    }

    public URI createThumbnailReadUrl(String profilePhotoKey) {
        return savedImageUrlFactory.create(thumbnailKey(profilePhotoKey));
    }

    public void deleteQuietly(String key) {
        if (key == null) {
            return;
        }
        deleteObjectQuietly(key);
        deleteObjectQuietly(thumbnailKey(key));
    }

    private void deleteObjectQuietly(String key) {
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(properties.bucket())
                    .key(key)
                    .build());
        } catch (RuntimeException ignored) {
            // DB 갱신 성공을 객체 정리 실패로 되돌리지 않고 별도 정리 대상으로 남깁니다.
        }
    }

    private String thumbnailKey(String profilePhotoKey) {
        int filenameStart = profilePhotoKey.lastIndexOf('/') + 1;
        return profilePhotoKey.substring(0, filenameStart) + "thumbnail.jpg";
    }

}
