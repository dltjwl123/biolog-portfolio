package com.biolog.biologserver.user.service;

import com.biolog.biologserver.auth.common.dto.UserResponse;
import com.biolog.biologserver.storage.service.ProfilePhotoStorage;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.domain.UserProfileDescription;
import com.biolog.biologserver.user.dto.UserProfileResponse;
import com.biolog.biologserver.user.repository.UserRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Objects;

@Service
public class UserProfileService {
    private final UserRepository userRepository;
    private final ProfilePhotoStorage profilePhotoStorage;

    public UserProfileService(UserRepository userRepository, ProfilePhotoStorage profilePhotoStorage) {
        this.userRepository = userRepository;
        this.profilePhotoStorage = profilePhotoStorage;
    }

    @Transactional(readOnly = true)
    public UserProfileResponse find(Integer userId) {
        User user = requireExistingUser(userId);
        return toResponse(user);
    }

    public UserResponse toUserResponse(User user) {
        return UserResponse.from(user, profilePhotoUrl(user));
    }

    @Transactional
    public UserProfileResponse updateSaved(Integer userId, String requestedDescription, String photoKey,
                                           boolean removePhoto, boolean invisible) {
        User user = requireActiveUser(userId);
        String description = UserProfileDescription.normalize(requestedDescription);
        String previous = user.getProfilePhotoPath();
        String next = photoKey != null ? photoKey : removePhoto ? null : previous;
        user.updateProfile(description, next, invisible);
        User saved = userRepository.saveAndFlush(user);
        if (!Objects.equals(previous, next)) {
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new org.springframework.transaction.support.TransactionSynchronization() {
                        @Override public void afterCommit() { profilePhotoStorage.deleteQuietly(previous); }
                    });
        }
        return toResponse(saved);
    }

    private User requireActiveUser(Integer userId) {
        User user = userRepository.findByIdAndDeletedAtIsNull(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "사용자를 찾을 수 없습니다."));
        return user;
    }

    private User requireExistingUser(Integer userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "사용자를 찾을 수 없습니다."));
    }

    private UserProfileResponse toResponse(User user) {
        return UserProfileResponse.from(user, profilePhotoUrl(user));
    }

    private String profilePhotoUrl(User user) {
        return user.getPublicProfilePhotoPath() == null
                ? null
                : profilePhotoStorage.createSavedImageReadUrl(
                        user.getPublicProfilePhotoPath()
                ).toString();
    }
}
