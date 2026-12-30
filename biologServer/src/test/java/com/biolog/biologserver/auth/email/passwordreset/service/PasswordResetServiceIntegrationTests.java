package com.biolog.biologserver.auth.email.passwordreset.service;

import com.biolog.biologserver.auth.common.service.AuthenticatedUserService;
import com.biolog.biologserver.auth.common.service.AuthSessionService;
import com.biolog.biologserver.auth.email.passwordreset.domain.PasswordResetRequest;
import com.biolog.biologserver.auth.email.passwordreset.dto.PasswordResetConfirmationResponse;
import com.biolog.biologserver.auth.email.passwordreset.repository.PasswordResetRequestRepository;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class PasswordResetServiceIntegrationTests {

    @Autowired
    private PasswordResetService passwordResetService;

    @Autowired
    private PasswordResetRequestRepository passwordResetRequestRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AuthSessionService sessions;

    @Autowired
    private AuthenticatedUserService authenticatedUserService;

    @AfterEach
    void cleanUp() {
        passwordResetRequestRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void resetsPasswordWithSingleUseTokenAndInvalidatesExistingSession() {
        User user = userRepository.saveAndFlush(User.emailUser(
                "observer@example.com",
                passwordEncoder.encode("password123"),
                "observer"
        ));
        String previousAccessToken = sessions.createSession(user).accessToken();
        saveRequest("observer@example.com", "123456", LocalDateTime.now().plusMinutes(3));

        PasswordResetConfirmationResponse confirmation =
                passwordResetService.confirmCode("OBSERVER@example.com", "123456");
        passwordResetService.resetPassword(confirmation.resetToken(), "next-password");

        User changedUser = userRepository.findById(user.getId()).orElseThrow();
        assertTrue(passwordEncoder.matches("next-password", changedUser.getPassword()));
        assertEquals(1, changedUser.getCredentialVersion());
        assertThrows(
                ResponseStatusException.class,
                () -> authenticatedUserService.requireUser("Bearer " + previousAccessToken)
        );

        ResponseStatusException reusedToken = assertThrows(
                ResponseStatusException.class,
                () -> passwordResetService.resetPassword(
                        confirmation.resetToken(),
                        "another-password"
                )
        );
        assertEquals(HttpStatus.BAD_REQUEST, reusedToken.getStatusCode());
    }

    @Test
    void rejectsIncorrectOrExpiredCode() {
        saveRequest("observer@example.com", "123456", LocalDateTime.now().minusSeconds(1));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> passwordResetService.confirmCode(
                        "observer@example.com",
                        "654321"
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }

    @Test
    void passwordResetRequestDoesNotRevealMissingAccount() {
        long expirationSeconds = passwordResetService
                .requestCode("missing@example.com")
                .expiresInSeconds();

        assertTrue(expirationSeconds > 0);
        assertTrue(passwordResetRequestRepository.findAll().isEmpty());
    }

    @Test
    void rejectsCodeAfterFiveFailedAttempts() {
        saveRequest("observer@example.com", "123456", LocalDateTime.now().plusMinutes(3));
        for (int attempt = 0; attempt < 5; attempt += 1) {
            assertThrows(
                    ResponseStatusException.class,
                    () -> passwordResetService.confirmCode(
                            "observer@example.com",
                            "654321"
                    )
            );
        }

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> passwordResetService.confirmCode(
                        "observer@example.com",
                        "123456"
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }

    private void saveRequest(String email, String code, LocalDateTime expiresAt) {
        passwordResetRequestRepository.saveAndFlush(new PasswordResetRequest(
                email,
                passwordEncoder.encode(code),
                expiresAt
        ));
    }
}
