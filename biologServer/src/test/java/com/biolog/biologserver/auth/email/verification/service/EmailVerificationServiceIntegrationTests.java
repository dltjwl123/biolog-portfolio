package com.biolog.biologserver.auth.email.verification.service;

import com.biolog.biologserver.auth.email.verification.domain.EmailVerification;
import com.biolog.biologserver.auth.email.verification.domain.EmailVerificationPurpose;
import com.biolog.biologserver.auth.email.verification.repository.EmailVerificationRepository;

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
class EmailVerificationServiceIntegrationTests {

    @Autowired
    private EmailVerificationService emailVerificationService;

    @Autowired
    private EmailVerificationRepository emailVerificationRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @AfterEach
    void cleanUp() {
        emailVerificationRepository.deleteAll();
    }

    @Test
    void rejectsCorrectCodeAfterFiveFailedAttempts() {
        saveVerification("observer@example.com", "123456");

        for (int attempt = 0; attempt < 5; attempt += 1) {
            assertThrows(
                    ResponseStatusException.class,
                    () -> emailVerificationService.confirmCode(
                            "observer@example.com",
                            "654321"
                    )
            );
        }

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> emailVerificationService.confirmCode(
                        "observer@example.com",
                        "123456"
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }

    @Test
    void renewingCodeResetsFailedAttemptLimit() {
        saveVerification("observer@example.com", "123456");
        for (int attempt = 0; attempt < 5; attempt += 1) {
            assertThrows(
                    ResponseStatusException.class,
                    () -> emailVerificationService.confirmCode(
                            "observer@example.com",
                            "654321"
                    )
            );
        }

        EmailVerification verification = emailVerificationRepository
                .findByEmail("observer@example.com")
                .orElseThrow();
        verification.renew(
                passwordEncoder.encode("234567"),
                LocalDateTime.now().plusMinutes(3)
        );
        emailVerificationRepository.saveAndFlush(verification);

        assertTrue(emailVerificationService
                .confirmCode("observer@example.com", "234567")
                .verified());
    }

    @Test
    void recoveryEmailCodeCannotBeUsedForEmailSignUp() {
        emailVerificationRepository.saveAndFlush(new EmailVerification(
                "observer@example.com",
                passwordEncoder.encode("123456"),
                LocalDateTime.now().plusMinutes(3),
                EmailVerificationPurpose.RECOVERY_EMAIL_REGISTRATION
        ));

        ResponseStatusException wrongPurpose = assertThrows(
                ResponseStatusException.class,
                () -> emailVerificationService.confirmCode(
                        "observer@example.com",
                        "123456"
                )
        );
        assertEquals(HttpStatus.BAD_REQUEST, wrongPurpose.getStatusCode());

        assertTrue(emailVerificationService.confirmCode(
                "observer@example.com",
                "123456",
                EmailVerificationPurpose.RECOVERY_EMAIL_REGISTRATION
        ).verified());
    }

    private void saveVerification(String email, String code) {
        emailVerificationRepository.saveAndFlush(new EmailVerification(
                email,
                passwordEncoder.encode(code),
                LocalDateTime.now().plusMinutes(3)
        ));
    }
}
