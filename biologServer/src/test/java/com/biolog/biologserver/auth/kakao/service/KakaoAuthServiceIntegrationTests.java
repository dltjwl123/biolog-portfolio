package com.biolog.biologserver.auth.kakao.service;

import com.biolog.biologserver.auth.common.dto.AuthResponse;
import com.biolog.biologserver.auth.common.service.AuthSessionService;
import com.biolog.biologserver.auth.kakao.domain.KakaoIdentity;
import com.biolog.biologserver.auth.kakao.dto.KakaoLoginResponse;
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
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class KakaoAuthServiceIntegrationTests {

    @Autowired
    private KakaoAuthService kakaoAuthService;

    @Autowired
    private AuthSessionService authSessionService;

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
    }

    @Test
    void firstKakaoLoginRequiresRegistrationAndCompletesIt() {
        KakaoLoginResponse login = kakaoAuthService.login(new KakaoIdentity("kakao-subject-1"));

        assertTrue(login.registrationRequired());
        assertNotNull(login.registrationToken());
        assertNull(login.accessToken());

        verifyRecoveryEmail("kakao@example.com");
        AuthResponse registration = completeRegistration(
                login.registrationToken(),
                " kakao-user ",
                "",
                "KAKAO@example.com"
        );

        assertEquals("Bearer", registration.tokenType());
        assertEquals("kakao-user", registration.user().nickname());
        assertNull(registration.user().email());
        assertEquals(registration.user(), authSessionService.currentUser(registration.accessToken()));
        assertTrue(socialAccountRepository.existsByProviderAndProviderId(
                SocialProvider.KAKAO.getValue(),
                "kakao-subject-1"
        ));

        User savedUser = userRepository.findById(registration.user().id()).orElseThrow();
        assertNull(savedUser.getEmail());
        assertNull(savedUser.getPassword());
        assertEquals("kakao@example.com", savedUser.getRecoveryEmail());
        assertNotNull(savedUser.getRecoveryEmailVerifiedAt());
        SocialAccountHistory history = socialAccountHistoryRepository
                .findAllByUserIdOrderByIdAsc(savedUser.getId())
                .getFirst();
        assertEquals(SocialProvider.KAKAO.getValue(), history.getProvider());
        assertEquals("kakao-subject-1", history.getProviderId());
        assertEquals("connected", history.getStatus());
    }

    @Test
    void registeredKakaoAccountLogsInWithoutRegistration() {
        KakaoLoginResponse firstLogin = kakaoAuthService.login(new KakaoIdentity("kakao-subject-2"));
        verifyRecoveryEmail("existing-kakao@example.com");
        AuthResponse registration = completeRegistration(
                firstLogin.registrationToken(),
                "existing-kakao-user",
                "",
                "existing-kakao@example.com"
        );

        KakaoLoginResponse login = kakaoAuthService.login(new KakaoIdentity("kakao-subject-2"));

        assertFalse(login.registrationRequired());
        assertNull(login.registrationToken());
        assertNotNull(login.accessToken());
        assertEquals("Bearer", login.tokenType());
        assertEquals(registration.user(), login.user());
        assertEquals(login.user(), authSessionService.currentUser(login.accessToken()));
    }

    @Test
    void registrationTokenCannotBeUsedTwiceOrAsAccessToken() {
        String registrationToken = kakaoAuthService
                .login(new KakaoIdentity("kakao-subject-3"))
                .registrationToken();

        ResponseStatusException accessTokenError = assertThrows(
                ResponseStatusException.class,
                () -> authSessionService.currentUser(registrationToken)
        );
        assertEquals(HttpStatus.UNAUTHORIZED, accessTokenError.getStatusCode());

        verifyRecoveryEmail("first-kakao@example.com");
        completeRegistration(
                registrationToken,
                "first-kakao-nickname",
                "",
                "first-kakao@example.com"
        );

        ResponseStatusException duplicate = assertThrows(
                ResponseStatusException.class,
                () -> completeRegistration(
                        registrationToken,
                        "second-kakao-nickname",
                        "",
                        "first-kakao@example.com"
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
        return kakaoAuthService.completeRegistration(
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
}
