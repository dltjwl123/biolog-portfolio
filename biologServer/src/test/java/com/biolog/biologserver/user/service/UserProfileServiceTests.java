package com.biolog.biologserver.user.service;

import com.biolog.biologserver.storage.service.ProfilePhotoStorage;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.dto.UserProfileResponse;
import com.biolog.biologserver.user.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class UserProfileServiceTests {
    @BeforeEach
    void beginSynchronization() {
        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void clearSynchronization() {
        org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
    }
    @Test
    void returnsNotFoundWhenPhysicallyDeletedUserDoesNotExist() {
        UserRepository userRepository = mock(UserRepository.class);
        ProfilePhotoStorage profilePhotoStorage = mock(ProfilePhotoStorage.class);
        UserProfileService service = new UserProfileService(userRepository, profilePhotoStorage);
        when(userRepository.findById(17)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.find(17)
        );

        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        verify(userRepository).findById(17);
        verifyNoMoreInteractions(userRepository, profilePhotoStorage);
    }

    @Test
    void removesExistingProfilePhotoWhenRequested() {
        UserRepository userRepository = mock(UserRepository.class);
        ProfilePhotoStorage profilePhotoStorage = mock(ProfilePhotoStorage.class);
        UserProfileService service = new UserProfileService(userRepository, profilePhotoStorage);
        User user = User.socialUser("observer", "기존 소개", "observer@example.com");
        String profilePhotoPath =
                "development/profile_photos/17/123e4567-e89b-12d3-a456-426614174000.jpg";
        ReflectionTestUtils.setField(user, "id", 17);
        ReflectionTestUtils.setField(user, "createdAt", LocalDateTime.of(2026, 8, 31, 12, 0));
        ReflectionTestUtils.setField(
                user,
                "profilePhotoPath",
                profilePhotoPath
        );
        when(userRepository.findByIdAndDeletedAtIsNull(17)).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(user)).thenReturn(user);

        UserProfileResponse response = service.updateSaved(17, "수정된 소개", null, true, true);

        assertThat(response.description()).isEqualTo("수정된 소개");
        assertThat(response.profilePhotoUrl()).isNull();
        org.mockito.Mockito.verifyNoInteractions(profilePhotoStorage);
        org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations()
                .forEach(org.springframework.transaction.support.TransactionSynchronization::afterCommit);
        verify(profilePhotoStorage).deleteQuietly(profilePhotoPath);
    }

    @Test
    void storesUploadedObjectKeyAndReturnsCdnUrl() {
        UserRepository userRepository = mock(UserRepository.class);
        ProfilePhotoStorage profilePhotoStorage = mock(ProfilePhotoStorage.class);
        UserProfileService service = new UserProfileService(userRepository, profilePhotoStorage);
        User user = User.socialUser("observer", "기존 소개", "observer@example.com");
        ReflectionTestUtils.setField(user, "id", 17);
        ReflectionTestUtils.setField(user, "createdAt", LocalDateTime.of(2026, 8, 31, 12, 0));
        String key = "development/profile_photos/17/profile.jpg";
        when(userRepository.findByIdAndDeletedAtIsNull(17)).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(user)).thenReturn(user);
        when(profilePhotoStorage.createSavedImageReadUrl(key))
                .thenReturn(URI.create("https://bucket.test/profile.jpg?signature=test"));

        UserProfileResponse response = service.updateSaved(17, "수정된 소개", key, false, true);

        assertThat(user.getProfilePhotoPath()).isEqualTo(key);
        assertThat(response.profilePhotoUrl()).isEqualTo("https://bucket.test/profile.jpg?signature=test");
        assertThat(response.isActivityInvisible()).isTrue();
        verify(userRepository).saveAndFlush(user);
        verify(profilePhotoStorage).createSavedImageReadUrl(key);
    }
}
