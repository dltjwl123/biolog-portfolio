package com.biolog.biologserver.auth.naver.service;

import com.biolog.biologserver.auth.common.dto.AuthResponse;
import com.biolog.biologserver.auth.common.service.AuthSessionService;
import com.biolog.biologserver.auth.naver.client.NaverTokenVerifier;
import com.biolog.biologserver.auth.naver.domain.NaverIdentity;
import com.biolog.biologserver.auth.naver.dto.NaverLoginResponse;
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
@Import(NaverAuthServiceIntegrationTests.NaverTokenVerifierTestConfig.class)
class NaverAuthServiceIntegrationTests {

    @Autowired
    private NaverAuthService naverAuthService;

    @Autowired
    private AuthSessionService authSessionService;

    @Autowired
    private FakeNaverTokenVerifier naverTokenVerifier;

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
        naverTokenVerifier.clear();
    }

    @Test
    void firstNaverLoginRequiresRegistrationAndCompletesIt() {
        naverTokenVerifier.accept("naver-access-token", "naver-subject-1");

        NaverLoginResponse login = naverAuthService.login("naver-access-token");

        assertTrue(login.registrationRequired());
        assertNotNull(login.registrationToken());
        assertNull(login.accessToken());

        verifyRecoveryEmail("naver@example.com");
        AuthResponse registration = completeRegistration(
                login.registrationToken(),
                " naver-user ",
                "",
                "NAVER@example.com"
        );

        assertEquals("Bearer", registration.tokenType());
        assertEquals("naver-user", registration.user().nickname());
        assertNull(registration.user().email());
        assertEquals(registration.user(), authSessionService.currentUser(registration.accessToken()));
        assertTrue(socialAccountRepository.existsByProviderAndProviderId(
                SocialProvider.NAVER.getValue(),
                "naver-subject-1"
        ));

        User savedUser = userRepository.findById(registration.user().id()).orElseThrow();
        assertNull(savedUser.getEmail());
        assertNull(savedUser.getPassword());
        assertEquals("naver@example.com", savedUser.getRecoveryEmail());
        assertNotNull(savedUser.getRecoveryEmailVerifiedAt());
        SocialAccountHistory history = socialAccountHistoryRepository
                .findAllByUserIdOrderByIdAsc(savedUser.getId())
                .getFirst();
        assertEquals(SocialProvider.NAVER.getValue(), history.getProvider());
        assertEquals("naver-subject-1", history.getProviderId());
        assertEquals("connected", history.getStatus());
    }

    @Test
    void registeredNaverAccountLogsInWithoutRegistration() {
        naverTokenVerifier.accept("first-token", "naver-subject-2");
        NaverLoginResponse firstLogin = naverAuthService.login("first-token");
        verifyRecoveryEmail("existing-naver@example.com");
        AuthResponse registration = completeRegistration(
                firstLogin.registrationToken(),
                "existing-naver-user",
                "",
                "existing-naver@example.com"
        );

        naverTokenVerifier.accept("second-token", "naver-subject-2");
        NaverLoginResponse login = naverAuthService.login("second-token");

        assertFalse(login.registrationRequired());
        assertNull(login.registrationToken());
        assertNotNull(login.accessToken());
        assertEquals("Bearer", login.tokenType());
        assertEquals(registration.user(), login.user());
        assertEquals(login.user(), authSessionService.currentUser(login.accessToken()));
    }

    @Test
    void invalidNaverTokenAndDuplicateRegistrationAreRejected() {
        ResponseStatusException invalidToken = assertThrows(
                ResponseStatusException.class,
                () -> naverAuthService.login("invalid-token")
        );
        assertEquals(HttpStatus.UNAUTHORIZED, invalidToken.getStatusCode());

        naverTokenVerifier.accept("valid-token", "naver-subject-3");
        String registrationToken = naverAuthService.login("valid-token").registrationToken();
        verifyRecoveryEmail("first-naver@example.com");
        completeRegistration(
                registrationToken,
                "first-nickname",
                "",
                "first-naver@example.com"
        );

        ResponseStatusException duplicate = assertThrows(
                ResponseStatusException.class,
                () -> completeRegistration(
                        registrationToken,
                        "second-nickname",
                        "",
                        "first-naver@example.com"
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
        return naverAuthService.completeRegistration(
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
    static class NaverTokenVerifierTestConfig {

        @Bean
        @Primary
        FakeNaverTokenVerifier fakeNaverTokenVerifier() {
            return new FakeNaverTokenVerifier();
        }
    }

    static class FakeNaverTokenVerifier implements NaverTokenVerifier {

        private final Map<String, String> subjectsByToken = new HashMap<>();

        void accept(String token, String subject) {
            subjectsByToken.put(token, subject);
        }

        void clear() {
            subjectsByToken.clear();
        }

        @Override
        public NaverIdentity verify(String accessToken) {
            String subject = subjectsByToken.get(accessToken);
            if (subject == null) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "유효하지 않은 네이버 토큰입니다.");
            }
            return new NaverIdentity(subject);
        }
    }
}
