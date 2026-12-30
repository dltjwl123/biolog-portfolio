package com.biolog.biologserver.user.domain;

import com.biolog.biologserver.user.repository.SocialAccountRepository;
import com.biolog.biologserver.user.repository.UserRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class UserEntityIntegrationTests {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SocialAccountRepository socialAccountRepository;

    @AfterEach
    void cleanUp() {
        socialAccountRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void socialUserHasNoEmailPasswordAndOnlyOneSocialAccount() {
        User user = User.socialUser("social-user", "social@example.com");
        new SocialAccount(user, SocialProvider.KAKAO, "kakao-user-id");

        assertNull(user.getEmail());
        assertNull(user.getPassword());
        assertEquals("social@example.com", user.getRecoveryEmail());
        assertNotNull(user.getRecoveryEmailVerifiedAt());
        assertFalse(user.isActivityInvisible());
        assertThrows(IllegalStateException.class,
                () -> new SocialAccount(user, SocialProvider.GOOGLE, "google-user-id"));
    }

    @Test
    void emailUserCannotHaveSocialAccount() {
        User user = User.emailUser("user@example.com", "hashed-password", "email-user");

        assertThrows(IllegalStateException.class,
                () -> new SocialAccount(user, SocialProvider.KAKAO, "kakao-user-id"));
    }

    @Test
    void sameProviderAndProviderIdCannotBeRegisteredTwice() {
        User firstUser = User.socialUser("first-user", "first@example.com");
        new SocialAccount(firstUser, SocialProvider.KAKAO, "same-kakao-id");
        userRepository.saveAndFlush(firstUser);

        User secondUser = User.socialUser("second-user", "second@example.com");
        new SocialAccount(secondUser, SocialProvider.KAKAO, "same-kakao-id");

        assertThrows(DataIntegrityViolationException.class,
                () -> userRepository.saveAndFlush(secondUser));
    }

    @Test
    void multipleUsersCanShareARecoveryEmail() {
        User firstUser = userRepository.saveAndFlush(User.socialUser(
                "first-user",
                "shared@example.com"
        ));

        User secondUser = userRepository.saveAndFlush(User.socialUser(
                "second-user",
                "shared@example.com"
        ));

        assertNotNull(secondUser.getId());
        assertEquals("shared@example.com", secondUser.getRecoveryEmail());
        assertEquals(
                firstUser.getId(),
                userRepository.findByNicknameAndRecoveryEmailAndDeletedAtIsNull(
                        "first-user",
                        "shared@example.com"
                ).orElseThrow().getId()
        );
        assertTrue(userRepository.findByNicknameAndRecoveryEmailAndDeletedAtIsNull(
                "unknown-user",
                "shared@example.com"
        ).isEmpty());
    }

    @Test
    void profileDescriptionAndPhotoPathArePersisted() {
        User user = User.emailUser(
                "profile@example.com",
                "hashed-password",
                "profile-user",
                "새와 식물을 관찰합니다. 🌿"
        );
        user.updateProfile(user.getDescription(), "7/profile.jpg");

        User saved = userRepository.saveAndFlush(user);
        User found = userRepository.findById(saved.getId()).orElseThrow();

        assertEquals("새와 식물을 관찰합니다. 🌿", found.getDescription());
        assertEquals("7/profile.jpg", found.getProfilePhotoPath());
    }
}
