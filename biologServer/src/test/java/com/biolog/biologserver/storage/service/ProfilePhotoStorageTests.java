package com.biolog.biologserver.storage.service;

import com.biolog.biologserver.storage.config.CdnStorageProperties;
import com.biolog.biologserver.storage.config.S3StorageProperties;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.S3Client;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ProfilePhotoStorageTests {
    @Test
    void createsCdnReadUrlsForProfilePhotoAndThumbnail() {
        ProfilePhotoStorage storage = storage(mock(S3Client.class));
        String key = "development/profile_photos/7/profile.jpg";

        URI profilePhotoUrl = storage.createSavedImageReadUrl(key);
        URI thumbnailUrl = storage.createThumbnailReadUrl(key);

        assertThat(profilePhotoUrl).isEqualTo(
                URI.create("https://images.example.org/profile_photos/7/profile.jpg")
        );
        assertThat(thumbnailUrl).isEqualTo(
                URI.create("https://images.example.org/profile_photos/7/thumbnail.jpg")
        );
    }

    @Test
    void deletesStoredObject() {
        S3Client s3Client = mock(S3Client.class);
        ProfilePhotoStorage storage = storage(s3Client);
        String key = "development/profile_photos/7/profile.jpg";

        storage.deleteQuietly(key);

        ArgumentCaptor<DeleteObjectRequest> requestCaptor = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(s3Client, org.mockito.Mockito.times(2)).deleteObject(requestCaptor.capture());
        assertThat(requestCaptor.getAllValues()).extracting(DeleteObjectRequest::bucket)
                .containsExactly("profile-images", "profile-images");
        assertThat(requestCaptor.getAllValues()).extracting(DeleteObjectRequest::key)
                .containsExactly(key, "development/profile_photos/7/thumbnail.jpg");
    }

    private ProfilePhotoStorage storage(S3Client s3Client) {
        S3StorageProperties properties = new S3StorageProperties(
                "profile-images",
                "us-east-1",
                "development"
        );
        SavedImageUrlFactory urlFactory = new SavedImageUrlFactory(
                new CdnStorageProperties(URI.create("https://images.example.org")),
                properties
        );
        return new ProfilePhotoStorage(s3Client, properties, urlFactory);
    }

}
