package com.biolog.biologserver.auth.google.service;

import com.biolog.biologserver.auth.common.dto.AuthResponse;
import com.biolog.biologserver.auth.common.service.AuthSessionService;
import com.biolog.biologserver.auth.google.client.GoogleTokenVerifier;
import com.biolog.biologserver.auth.google.domain.GoogleIdentity;
import com.biolog.biologserver.auth.google.dto.GoogleLoginResponse;
import com.biolog.biologserver.auth.email.verification.domain.EmailVerification;
import com.biolog.biologserver.auth.email.verification.domain.EmailVerificationPurpose;
import com.biolog.biologserver.auth.email.verification.repository.EmailVerificationRepository;
import com.biolog.biologserver.legal.domain.LegalTerm;
import com.biolog.biologserver.legal.repository.LegalTermRepository;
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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Import(GoogleAuthServiceIntegrationTests.GoogleTokenVerifierTestConfig.class)
class GoogleAuthServiceIntegrationTests {

    @Autowired
    private GoogleAuthService googleAuthService;

    @Autowired
    private AuthSessionService authSessionService;

    @Autowired
    private FakeGoogleTokenVerifier googleTokenVerifier;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SocialAccountRepository socialAccountRepository;

    @Autowired
    private SocialAccountHistoryRepository socialAccountHistoryRepository;

    @Autowired
    private EmailVerificationRepository emailVerificationRepository;

    @Autowired
    private LegalTermRepository legalTermRepository;

    @AfterEach
    void cleanUp() {
        socialAccountHistoryRepository.deleteAll();
        socialAccountRepository.deleteAll();
        userRepository.deleteAll();
        emailVerificationRepository.deleteAll();
        googleTokenVerifier.clear();
    }

    @Test
    void firstGoogleLoginRequiresRegistrationAndCompletesIt() {
        googleTokenVerifier.accept("google-id-token", "google-subject-1");

        GoogleLoginResponse login = googleAuthService.login("google-id-token");

        assertTrue(login.registrationRequired());
        assertNotNull(login.registrationToken());
        assertNull(login.accessToken());

        verifyRecoveryEmail("google@example.com");
        AuthResponse registration = completeRegistration(
                login.registrationToken(),
                " google-user ",
                "",
                "GOOGLE@example.com"
        );

        assertEquals("Bearer", registration.tokenType());
        assertEquals("google-user", registration.user().nickname());
        assertNull(registration.user().email());
        assertEquals(registration.user(), authSessionService.currentUser(registration.accessToken()));
        assertTrue(socialAccountRepository.existsByProviderAndProviderId(
                SocialProvider.GOOGLE.getValue(),
                "google-subject-1"
        ));

        User savedUser = userRepository.findById(registration.user().id()).orElseThrow();
        assertNull(savedUser.getEmail());
        assertNull(savedUser.getPassword());
        assertEquals("google@example.com", savedUser.getRecoveryEmail());
        assertNotNull(savedUser.getRecoveryEmailVerifiedAt());
        SocialAccountHistory history = socialAccountHistoryRepository
                .findAllByUserIdOrderByIdAsc(savedUser.getId())
                .getFirst();
        assertEquals(SocialProvider.GOOGLE.getValue(), history.getProvider());
        assertEquals("google-subject-1", history.getProviderId());
        assertEquals("connected", history.getStatus());
    }

    @Test
    void registeredGoogleAccountLogsInWithoutRegistration() {
        googleTokenVerifier.accept("first-token", "google-subject-2");
        GoogleLoginResponse firstLogin = googleAuthService.login("first-token");
        verifyRecoveryEmail("existing-google@example.com");
        AuthResponse registration = completeRegistration(
                firstLogin.registrationToken(),
                "existing-google-user",
                "",
                "existing-google@example.com"
        );

        googleTokenVerifier.accept("second-token", "google-subject-2");
        GoogleLoginResponse login = googleAuthService.login("second-token");

        assertFalse(login.registrationRequired());
        assertNull(login.registrationToken());
        assertNotNull(login.accessToken());
        assertEquals("Bearer", login.tokenType());
        assertEquals(registration.user(), login.user());
        assertEquals(login.user(), authSessionService.currentUser(login.accessToken()));
    }

    @Test
    void registrationRequiresVerifiedRecoveryEmail() {
        googleTokenVerifier.accept("unverified-token", "google-subject-unverified");
        String registrationToken = googleAuthService.login("unverified-token").registrationToken();

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> completeRegistration(
                        registrationToken,
                        "unverified-user",
                        "",
                        "unverified@example.com"
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertFalse(userRepository.existsByRecoveryEmail("unverified@example.com"));
    }

    @Test
    void registrationTokenCannotBeUsedTwiceOrAsAccessToken() {
        googleTokenVerifier.accept("google-id-token", "google-subject-3");
        String registrationToken = googleAuthService.login("google-id-token").registrationToken();

        ResponseStatusException accessTokenError = assertThrows(
                ResponseStatusException.class,
                () -> authSessionService.currentUser(registrationToken)
        );
        assertEquals(HttpStatus.UNAUTHORIZED, accessTokenError.getStatusCode());

        verifyRecoveryEmail("first-google@example.com");
        completeRegistration(
                registrationToken,
                "first-nickname",
                "",
                "first-google@example.com"
        );

        ResponseStatusException duplicate = assertThrows(
                ResponseStatusException.class,
                () -> completeRegistration(
                        registrationToken,
                        "second-nickname",
                        "",
                        "first-google@example.com"
                )
        );
        assertEquals(HttpStatus.CONFLICT, duplicate.getStatusCode());
    }

    private AuthResponse completeRegistration(
            String registrationToken,
            String nickname,
            String description,
            String recoveryEmail
    ) {
        return googleAuthService.completeRegistration(
                registrationToken,
                nickname,
                description,
                recoveryEmail,
                requiredTermIds()
        );
    }

    private List<Long> requiredTermIds() {
        return legalTermRepository.findActive(Instant.now()).stream()
                .filter(LegalTerm::isRequired)
                .map(LegalTerm::getId)
                .toList();
    }

    private void verifyRecoveryEmail(String email) {
        EmailVerification verification = new EmailVerification(
                email,
                "unused-hash",
                LocalDateTime.now().plusMinutes(3),
                EmailVerificationPurpose.RECOVERY_EMAIL_REGISTRATION
        );
        verification.markVerified(LocalDateTime.now());
        emailVerificationRepository.saveAndFlush(verification);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class GoogleTokenVerifierTestConfig {

        @Bean
        @Primary
        FakeGoogleTokenVerifier fakeGoogleTokenVerifier() {
            return new FakeGoogleTokenVerifier();
        }
    }

    static class FakeGoogleTokenVerifier implements GoogleTokenVerifier {

        private final Map<String, String> subjectsByToken = new HashMap<>();

        void accept(String token, String subject) {
            subjectsByToken.put(token, subject);
        }

        void clear() {
            subjectsByToken.clear();
        }

        @Override
        public GoogleIdentity verify(String idToken) {
            String subject = subjectsByToken.get(idToken);
            if (subject == null) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "유효하지 않은 Google 토큰입니다.");
            }
            return new GoogleIdentity(subject);
        }
    }
}
