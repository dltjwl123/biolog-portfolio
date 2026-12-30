package com.biolog.biologserver.user.service;

import com.biolog.biologserver.accountdeletion.domain.AccountDeletionStatus;
import com.biolog.biologserver.accountdeletion.repository.AccountDeletionRequestRepository;
import com.biolog.biologserver.accountdeletion.service.UserObjectStorageCleaner;
import com.biolog.biologserver.user.domain.SocialAccount;
import com.biolog.biologserver.user.domain.SocialAccountHistory;
import com.biolog.biologserver.user.domain.SocialProvider;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.SocialAccountHistoryRepository;
import com.biolog.biologserver.user.repository.SocialAccountRepository;
import com.biolog.biologserver.user.repository.UserRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class UserDeactivationServiceIntegrationTests {

    @Autowired
    private UserDeactivationService userDeactivationService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SocialAccountRepository socialAccountRepository;

    @Autowired
    private SocialAccountHistoryRepository socialAccountHistoryRepository;

    @Autowired
    private AccountDeletionRequestRepository deletionRequestRepository;

    @MockitoBean
    private UserObjectStorageCleaner storageCleaner;

    @AfterEach
    void cleanUp() {
        deletionRequestRepository.deleteAll();
        socialAccountHistoryRepository.deleteAll();
        socialAccountRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void deletesSocialUserAndAccountHistory() {
        User user = User.socialUser("observer", "observer@example.com");
        SocialAccount socialAccount = new SocialAccount(
                user,
                SocialProvider.KAKAO,
                "kakao-subject"
        );
        User savedUser = userRepository.saveAndFlush(user);
        socialAccountHistoryRepository.saveAndFlush(
                SocialAccountHistory.connected(socialAccount)
        );

        userDeactivationService.deactivate(savedUser.getId(), "observer");

        assertFalse(userRepository.findById(savedUser.getId()).isPresent());
        assertFalse(userRepository.findByIdAndDeletedAtIsNull(savedUser.getId()).isPresent());
        assertFalse(socialAccountRepository.existsByProviderAndProviderId(
                SocialProvider.KAKAO.getValue(),
                "kakao-subject"
        ));

        assertTrue(socialAccountHistoryRepository
                .findAllByUserIdOrderByIdAsc(savedUser.getId())
                .isEmpty());
        assertCompletedDeletionRequest();
    }

    @Test
    void rejectsMismatchedNicknameWithoutChangingUser() {
        User user = User.socialUser("observer", "observer@example.com");
        SocialAccount socialAccount = new SocialAccount(
                user,
                SocialProvider.GOOGLE,
                "google-subject"
        );
        User savedUser = userRepository.saveAndFlush(user);
        socialAccountHistoryRepository.saveAndFlush(
                SocialAccountHistory.connected(socialAccount)
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> userDeactivationService.deactivate(savedUser.getId(), "wrong-nickname")
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        User activeUser = userRepository.findById(savedUser.getId()).orElseThrow();
        assertEquals(1, activeUser.getStatus());
        assertNull(activeUser.getDeletedAt());
        assertTrue(socialAccountRepository.existsByProviderAndProviderId(
                SocialProvider.GOOGLE.getValue(),
                "google-subject"
        ));
        assertEquals(
                1,
                socialAccountHistoryRepository
                        .findAllByUserIdOrderByIdAsc(savedUser.getId())
                        .size()
        );
    }

    @Test
    void deletesEmailUserWithoutSocialHistory() {
        User savedUser = userRepository.saveAndFlush(User.emailUser(
                "observer@example.com",
                "hashed-password",
                "email-observer"
        ));

        userDeactivationService.deactivate(savedUser.getId(), "email-observer");

        assertFalse(userRepository.findById(savedUser.getId()).isPresent());
        assertTrue(
                socialAccountHistoryRepository
                        .findAllByUserIdOrderByIdAsc(savedUser.getId())
                        .isEmpty()
        );
        assertCompletedDeletionRequest();
    }

    private void assertCompletedDeletionRequest() {
        var deletionRequest = deletionRequestRepository.findAll().getFirst();
        assertEquals(AccountDeletionStatus.COMPLETED, deletionRequest.getStatus());
        assertNull(deletionRequest.getUserId());
        assertTrue(deletionRequest.getCompletedAt() != null);
        assertTrue(deletionRequest.getExpiresAt() != null);
    }
}
