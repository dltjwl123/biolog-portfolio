package com.biolog.biologserver.auth.email.service;

import com.biolog.biologserver.auth.common.dto.AuthResponse;
import com.biolog.biologserver.auth.common.service.AuthSessionService;
import com.biolog.biologserver.auth.email.dto.EmailLoginRequest;
import com.biolog.biologserver.auth.email.dto.EmailSignUpRequest;
import com.biolog.biologserver.auth.email.verification.domain.EmailVerification;
import com.biolog.biologserver.auth.email.verification.repository.EmailVerificationRepository;
import com.biolog.biologserver.legal.domain.LegalTerm;
import com.biolog.biologserver.legal.repository.LegalTermRepository;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class EmailAuthServiceIntegrationTests {

    @Autowired
    private EmailAuthService emailAuthService;

    @Autowired
    private AuthSessionService authSessionService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmailVerificationRepository emailVerificationRepository;

    @Autowired
    private LegalTermRepository legalTermRepository;

    @AfterEach
    void cleanUp() {
        userRepository.deleteAll();
        emailVerificationRepository.deleteAll();
    }

    @Test
    void signUpHashesPasswordAndIssuesUsableToken() {
        verifyEmail("user@example.com");
        AuthResponse response = emailAuthService.signUp(signUpRequest(
                " USER@Example.com ", "password123", "biolog", "도시의 새를 관찰합니다. 🐦"
        ));

        assertEquals("user@example.com", response.user().email());
        assertEquals("biolog", response.user().nickname());
        assertEquals("도시의 새를 관찰합니다. 🐦", response.user().description());
        assertFalse(response.user().isActivityInvisible());
        assertEquals("Bearer", response.tokenType());
        assertTrue(response.accessToken().split("\\.").length == 3);
        assertNotEquals("password123", userRepository.findByEmailAndDeletedAtIsNull("user@example.com").orElseThrow().getPassword());
        User savedUser = userRepository.findByEmailAndDeletedAtIsNull("user@example.com").orElseThrow();
        assertEquals("user@example.com", savedUser.getRecoveryEmail());
        assertNotNull(savedUser.getRecoveryEmailVerifiedAt());
        assertTrue(emailVerificationRepository.findByEmail("user@example.com").isEmpty());
        assertEquals(response.user(), authSessionService.currentUser(response.accessToken()));
    }

    @Test
    void duplicateEmailAndIncorrectPasswordAreRejected() {
        verifyEmail("user@example.com");
        emailAuthService.signUp(signUpRequest("user@example.com", "password123", "biolog"));

        ResponseStatusException duplicate = assertThrows(ResponseStatusException.class,
                () -> emailAuthService.signUp(signUpRequest("USER@example.com", "another123", "other")));
        assertEquals(HttpStatus.CONFLICT, duplicate.getStatusCode());

        ResponseStatusException invalidCredentials = assertThrows(ResponseStatusException.class,
                () -> emailAuthService.login(new EmailLoginRequest("user@example.com", "wrong-password")));
        assertEquals(HttpStatus.UNAUTHORIZED, invalidCredentials.getStatusCode());
    }

    @Test
    void emailAvailabilityUsesNormalizedEmail() {
        verifyEmail("user@example.com");
        emailAuthService.signUp(signUpRequest("user@example.com", "password123", "biolog"));

        assertTrue(!emailAuthService.isEmailAvailable(" USER@EXAMPLE.COM "));
        assertTrue(emailAuthService.isEmailAvailable("new@example.com"));
    }

    @Test
    void passwordOverUtf8ByteLimitIsRejected() {
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> emailAuthService.signUp(signUpRequest("user@example.com", "가".repeat(22), "biolog")));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }

    @Test
    void missingRequiredTermRollsBackUserCreation() {
        verifyEmail("missing-terms@example.com");
        List<Long> requiredTermIds = requiredTermIds();
        List<Long> incompleteTermIds = requiredTermIds.subList(0, requiredTermIds.size() - 1);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> emailAuthService.signUp(new EmailSignUpRequest(
                        "missing-terms@example.com",
                        "password123",
                        "missing-terms",
                        "",
                        incompleteTermIds
                ))
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertTrue(userRepository.findByEmailAndDeletedAtIsNull("missing-terms@example.com").isEmpty());
    }

    private EmailSignUpRequest signUpRequest(String email, String password, String nickname) {
        return signUpRequest(email, password, nickname, "");
    }

    private EmailSignUpRequest signUpRequest(
            String email,
            String password,
            String nickname,
            String description
    ) {
        return new EmailSignUpRequest(email, password, nickname, description, requiredTermIds());
    }

    private List<Long> requiredTermIds() {
        return legalTermRepository.findActive(Instant.now()).stream()
                .filter(LegalTerm::isRequired)
                .map(LegalTerm::getId)
                .toList();
    }

    private void verifyEmail(String email) {
        EmailVerification verification = new EmailVerification(
                email, "unused-hash", LocalDateTime.now().plusMinutes(3)
        );
        verification.markVerified(LocalDateTime.now());
        emailVerificationRepository.saveAndFlush(verification);
    }
}
