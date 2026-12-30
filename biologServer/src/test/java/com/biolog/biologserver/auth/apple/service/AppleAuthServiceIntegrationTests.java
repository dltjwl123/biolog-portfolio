package com.biolog.biologserver.auth.apple.service;

import com.biolog.biologserver.auth.common.dto.AuthResponse;
import com.biolog.biologserver.auth.common.service.AuthSessionService;
import com.biolog.biologserver.auth.apple.client.AppleTokenVerifier;
import com.biolog.biologserver.auth.apple.client.AppleAuthorizationClient;
import com.biolog.biologserver.auth.apple.repository.AppleAuthorizationRepository;
import com.biolog.biologserver.accountdeletion.repository.AccountDeletionRequestRepository;
import com.biolog.biologserver.accountdeletion.service.UserDeletionService;
import com.biolog.biologserver.accountdeletion.service.UserObjectStorageCleaner;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.doNothing;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;

import com.biolog.biologserver.auth.apple.domain.AppleIdentity;
import com.biolog.biologserver.auth.apple.dto.AppleLoginResponse;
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

@SpringBootTest(properties = "app.apple.tokens.encryption-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
@Import(AppleAuthServiceIntegrationTests.AppleTokenVerifierTestConfig.class)
class AppleAuthServiceIntegrationTests {

    @Autowired
    private AppleAuthService appleAuthService;

    @Autowired
    private AppleLoginChallengeService challenges;

    @Autowired
    private AuthSessionService authSessionService;

    @Autowired
    private FakeAppleTokenVerifier appleTokenVerifier;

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

    @Autowired private AppleAuthorizationRepository authorizations;
    @Autowired private AccountDeletionRequestRepository deletionRequests;
    @Autowired private UserDeletionService deletionService;
    @Autowired private AppleAuthorizationService authorizationService;
    @Autowired private FakeAuthorizationClient authorizationClient;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private UserObjectStorageCleaner storageCleaner;

    @AfterEach
    void cleanUp() {
        deletionRequests.deleteAll();
        authorizations.deleteAll();
        authorizationClient.reset();
        socialAccountHistoryRepository.deleteAll();
        socialAccountRepository.deleteAll();
        userRepository.deleteAll();
        emailVerificationRepository.deleteAll();
        appleTokenVerifier.clear();
    }

    @Test
    void loginChallengeCannotBeUsedTwiceOrInvented() {
        appleTokenVerifier.accept("apple-id-token", "apple-subject-replay");
        String nonce = challenges.create();
        appleAuthService.login("apple-id-token", nonce, "apple-id-token");
        assertThrows(ResponseStatusException.class,
                () -> appleAuthService.login("apple-id-token", nonce, "apple-id-token"));
        assertThrows(ResponseStatusException.class,
                () -> appleAuthService.login("apple-id-token", "not-issued", "apple-id-token"));
    }

    @Test
    void firstAppleLoginRequiresRegistrationAndCompletesIt() {
        appleTokenVerifier.accept("apple-id-token", "apple-subject-1");

        AppleLoginResponse login = appleAuthService.login("apple-id-token", challenges.create(), "apple-id-token");

        assertTrue(login.registrationRequired());
        assertNotNull(login.registrationToken());
        assertNull(login.accessToken());

        verifyRecoveryEmail("apple@example.com");
        AuthResponse registration = completeRegistration(
                login.registrationToken(),
                " apple-user ",
                "",
                "APPLE@example.com"
        );

        assertEquals("Bearer", registration.tokenType());
        assertEquals("apple-user", registration.user().nickname());
        assertNull(registration.user().email());
        assertEquals(registration.user(), authSessionService.currentUser(registration.accessToken()));
        assertTrue(socialAccountRepository.existsByProviderAndProviderId(
                SocialProvider.APPLE.getValue(),
                "apple-subject-1"
        ));

        User savedUser = userRepository.findById(registration.user().id()).orElseThrow();
        assertNull(savedUser.getEmail());
        assertNull(savedUser.getPassword());
        assertEquals("apple@example.com", savedUser.getRecoveryEmail());
        assertNotNull(savedUser.getRecoveryEmailVerifiedAt());
        SocialAccountHistory history = socialAccountHistoryRepository
                .findAllByUserIdOrderByIdAsc(savedUser.getId())
                .getFirst();
        assertEquals(SocialProvider.APPLE.getValue(), history.getProvider());
        assertEquals("apple-subject-1", history.getProviderId());
        assertEquals("connected", history.getStatus());
    }

    @Test
    void registeredAppleAccountLogsInWithoutRegistration() {
        appleTokenVerifier.accept("first-token", "apple-subject-2");
        AppleLoginResponse firstLogin = appleAuthService.login("first-token", challenges.create(), "first-token");
        verifyRecoveryEmail("existing-apple@example.com");
        AuthResponse registration = completeRegistration(
                firstLogin.registrationToken(),
                "existing-apple-user",
                "",
                "existing-apple@example.com"
        );

        appleTokenVerifier.accept("second-token", "apple-subject-2");
        AppleLoginResponse login = appleAuthService.login("second-token", challenges.create(), "second-token");

        assertFalse(login.registrationRequired());
        assertNull(login.registrationToken());
        assertNotNull(login.accessToken());
        assertEquals("Bearer", login.tokenType());
        assertEquals(registration.user(), login.user());
        assertEquals(login.user(), authSessionService.currentUser(login.accessToken()));
        assertNotNull(login.refreshToken());
        assertFalse(login.refreshToken().isBlank());
        assertTrue(login.expiresInSeconds() > 0);
        assertTrue(login.refreshExpiresAt().isAfter(Instant.now()));
    }

    @Test
    void registrationRequiresVerifiedRecoveryEmail() {
        appleTokenVerifier.accept("unverified-token", "apple-subject-unverified");
        String registrationToken = appleAuthService.login("unverified-token", challenges.create(), "unverified-token").registrationToken();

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
        appleTokenVerifier.accept("apple-id-token", "apple-subject-3");
        String registrationToken = appleAuthService.login("apple-id-token", challenges.create(), "apple-id-token").registrationToken();

        ResponseStatusException accessTokenError = assertThrows(
                ResponseStatusException.class,
                () -> authSessionService.currentUser(registrationToken)
        );
        assertEquals(HttpStatus.UNAUTHORIZED, accessTokenError.getStatusCode());

        verifyRecoveryEmail("first-apple@example.com");
        completeRegistration(
                registrationToken,
                "first-nickname",
                "",
                "first-apple@example.com"
        );

        ResponseStatusException duplicate = assertThrows(
                ResponseStatusException.class,
                () -> completeRegistration(
                        registrationToken,
                        "second-nickname",
                        "",
                        "first-apple@example.com"
                )
        );
        assertEquals(HttpStatus.CONFLICT, duplicate.getStatusCode());
    }

    @Test
    void authorizationCodeMustBelongToSameAppleIdentity() {
        appleTokenVerifier.accept("first", "subject-one");
        appleTokenVerifier.accept("other", "subject-two");
        authorizationClient.exchangedIdentity = "other";
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> appleAuthService.login("first", challenges.create(), "code"));
        assertEquals(HttpStatus.UNAUTHORIZED, error.getStatusCode());
        assertEquals(0, authorizations.count());
    }

    @Test
    void storesEncryptedTokenAndRevokesBeforeCompletingDeletion() {
        AuthResponse session = registeredUser("delete-success");
        var authorization = authorizations.findById("delete-success").orElseThrow();
        assertFalse(authorization.getEncryptedRefreshToken().contains("synthetic-refresh"));
        assertEquals(session.user().id(), authorization.getUserId());
        deletionService.requestDeletion(session.user().id(), session.user().nickname());
        assertEquals(1, authorizationClient.revocations);
        assertFalse(userRepository.existsById(session.user().id()));
        assertFalse(authorizations.existsById("delete-success"));
    }

    @Test
    void appleFailureLeavesDeletionPendingAndRetryCompletesIt() {
        AuthResponse session = registeredUser("delete-retry");
        authorizationClient.failRevoke = true;
        deletionService.requestDeletion(session.user().id(), session.user().nickname());
        assertNotNull(userRepository.findById(session.user().id()).orElseThrow().getDeletedAt());
        assertNotNull(authorizations.findById("delete-retry").orElseThrow().getEncryptedRefreshToken());
        assertEquals("PENDING", deletionRequests.findAll().getFirst().getStatus().name());
        authorizationClient.failRevoke = false;
        deletionService.retryPendingRequests();
        assertFalse(userRepository.existsById(session.user().id()));
        assertEquals(1, authorizationClient.revocations);
    }

    @Test
    void sameAppleAccountCannotRegisterAgainUntilPendingDeletionFinishes() {
        AuthResponse session = registeredUser("pending-apple");
        authorizationClient.failRevoke = true;
        deletionService.requestDeletion(session.user().id(), session.user().nickname());
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> appleAuthService.login("pending-apple", challenges.create(), "pending-apple"));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        authorizationClient.failRevoke = false;
        deletionService.retryPendingRequests();
        assertTrue(appleAuthService.login("pending-apple", challenges.create(), "pending-apple")
                .registrationRequired());
    }

    @Test
    void successfulRevocationIsNotRepeatedWhenStorageCleanupFails() {
        AuthResponse session = registeredUser("storage-retry");
        doThrow(new IllegalStateException("synthetic storage outage"))
                .when(storageCleaner).deleteAllForUser(eq(session.user().id()), any(java.util.UUID.class), anyInt());
        deletionService.requestDeletion(session.user().id(), session.user().nickname());
        assertNull(authorizations.findById("storage-retry").orElseThrow().getEncryptedRefreshToken());
        var request = deletionRequests.findAll().getFirst();
        assertEquals("PENDING", request.getStatus().name());
        verify(storageCleaner).deleteAllForUser(session.user().id(), request.getId(), 1);
        doNothing().when(storageCleaner).deleteAllForUser(eq(session.user().id()), any(java.util.UUID.class), anyInt());
        deletionService.retryPendingRequests();
        verify(storageCleaner).deleteAllForUser(session.user().id(), request.getId(), 2);
        assertFalse(userRepository.existsById(session.user().id()));
        assertEquals(1, authorizationClient.revocations);
    }

    @Test
    void legacyAccountMustReauthenticateBeforeDeactivation() {
        AuthResponse session = registeredUser("legacy");
        authorizations.deleteById("legacy");
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> deletionService.requestDeletion(session.user().id(), session.user().nickname()));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertNull(userRepository.findById(session.user().id()).orElseThrow().getDeletedAt());
        appleAuthService.login("legacy", challenges.create(), "legacy");
        deletionService.requestDeletion(session.user().id(), session.user().nickname());
        assertFalse(userRepository.existsById(session.user().id()));
    }

    @Test
    void abandonedRegistrationIsRevokedAndCleanupRetriesOnFailure() {
        appleTokenVerifier.accept("abandoned", "abandoned");
        appleAuthService.login("abandoned", challenges.create(), "abandoned");
        jdbc.update("update apple_authorization set expires_at = ? where subject = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(1)), "abandoned");
        authorizationClient.failRevoke = true;
        authorizationService.revokeAbandonedRegistrations();
        assertTrue(authorizations.existsById("abandoned"));
        authorizationClient.failRevoke = false;
        authorizationService.revokeAbandonedRegistrations();
        assertFalse(authorizations.existsById("abandoned"));
        assertEquals(1, authorizationClient.revocations);
    }

    @Test
    void returningUserReplacesRefreshTokenAndDeletionRevokesLatestToken() {
        AuthResponse session = registeredUser("token-refresh");
        appleTokenVerifier.accept("new-code", "token-refresh");
        AppleLoginResponse login = appleAuthService.login("new-code", challenges.create(), "new-code");
        assertFalse(login.registrationRequired());
        assertEquals(session.user().id(), authorizations.findById("token-refresh").orElseThrow().getUserId());
        deletionService.requestDeletion(session.user().id(), session.user().nickname());
        assertEquals("synthetic-refresh-new-code", authorizationClient.lastRevokedToken);
        assertEquals(1, authorizationClient.revocations);
    }

    @Test
    void expiredAuthorizationRejectsRegistrationAndRollsBackUserCreation() {
        appleTokenVerifier.accept("expired", "expired");
        String token = appleAuthService.login("expired", challenges.create(), "expired").registrationToken();
        verifyRecoveryEmail("expired@example.com");
        jdbc.update("update apple_authorization set expires_at = ? where subject = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(1)), "expired");
        long userCount = userRepository.count();
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> completeRegistration(token, "expired", "", "expired@example.com"));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals(userCount, userRepository.count());
        assertFalse(socialAccountRepository.existsByProviderAndProviderId(SocialProvider.APPLE.getValue(), "expired"));
        assertNull(authorizations.findById("expired").orElseThrow().getUserId());
    }

    @Test
    void abandonedCleanupPreservesUnexpiredAndRegisteredAuthorizations() {
        AuthResponse session = registeredUser("cleanup-member");
        appleTokenVerifier.accept("cleanup-pending", "cleanup-pending");
        appleAuthService.login("cleanup-pending", challenges.create(), "cleanup-pending");
        authorizationService.revokeAbandonedRegistrations();
        assertEquals(0, authorizationClient.revocations);
        assertTrue(authorizations.existsById("cleanup-pending"));
        assertEquals(session.user().id(), authorizations.findById("cleanup-member").orElseThrow().getUserId());
        assertNull(authorizations.findById("cleanup-member").orElseThrow().getExpiresAt());
    }

    @Test
    void administratorCanDeleteLegacyAppleAccountWithoutReauthentication() {
        AuthResponse session = registeredUser("admin-legacy");
        authorizations.deleteAll();
        var requestId = deletionService.requestAdminDeletion(session.user().id(), session.user().nickname(),
                "admin:test", "테스트 계정 삭제");
        assertEquals("COMPLETED", deletionRequests.findById(requestId).orElseThrow().getStatus().name());
        assertFalse(userRepository.existsById(session.user().id()));
        assertEquals(0, authorizationClient.revocations);
        verify(storageCleaner).deleteAllForUser(session.user().id(), requestId, 1);
        assertThrows(ResponseStatusException.class, () -> authSessionService.currentUser(session.accessToken()));
    }

    @Test
    void administratorDeletionRetriesAppleFailureBeforeDeletingStorage() {
        AuthResponse session = registeredUser("admin-retry");
        authorizationClient.failRevoke = true;
        var requestId = deletionService.requestAdminDeletion(session.user().id(), session.user().nickname(),
                "admin:test", "테스트 계정 삭제");
        assertEquals("PENDING", deletionRequests.findById(requestId).orElseThrow().getStatus().name());
        verify(storageCleaner, times(0)).deleteAllForUser(eq(session.user().id()), any(java.util.UUID.class), anyInt());
        assertThrows(ResponseStatusException.class, () -> authSessionService.currentUser(session.accessToken()));
        authorizationClient.failRevoke = false;
        deletionService.retryPendingRequests();
        assertEquals("COMPLETED", deletionRequests.findById(requestId).orElseThrow().getStatus().name());
        assertEquals(1, authorizationClient.revocations);
        verify(storageCleaner).deleteAllForUser(session.user().id(), requestId, 2);
        assertFalse(userRepository.existsById(session.user().id()));
    }

    private AuthResponse registeredUser(String subject) {
        appleTokenVerifier.accept(subject, subject);
        String token = appleAuthService.login(subject, challenges.create(), subject).registrationToken();
        verifyRecoveryEmail(subject + "@example.com");
        return completeRegistration(token, subject, "", subject + "@example.com");
    }

    private AuthResponse completeRegistration(
            String registrationToken,
            String nickname,
            String description,
            String recoveryEmail
    ) {
        return appleAuthService.completeRegistration(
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
    static class AppleTokenVerifierTestConfig {

        @Bean
        @Primary
        FakeAuthorizationClient fakeAuthorizationClient() { return new FakeAuthorizationClient(); }

        @Bean
        @Primary
        FakeAppleTokenVerifier fakeAppleTokenVerifier() {
            return new FakeAppleTokenVerifier();
        }
    }

    static class FakeAuthorizationClient implements AppleAuthorizationClient {
        int revocations;
        boolean failRevoke;
        String exchangedIdentity;
        String lastRevokedToken;
        void reset() { revocations = 0; failRevoke = false; exchangedIdentity = null; lastRevokedToken = null; }
        @Override
        public Tokens exchange(String code) {
            return new Tokens(exchangedIdentity == null ? code : exchangedIdentity, "synthetic-refresh-" + code);
        }
        @Override
        public void revoke(String token) {
            if (failRevoke) throw new IllegalStateException("synthetic Apple outage");
            lastRevokedToken = token;
            revocations++;
        }
    }

    static class FakeAppleTokenVerifier implements AppleTokenVerifier {

        private final Map<String, String> subjectsByToken = new HashMap<>();

        void accept(String token, String subject) {
            subjectsByToken.put(token, subject);
        }

        void clear() {
            subjectsByToken.clear();
        }

        @Override
        public AppleIdentity verify(String idToken, String nonce) {
            String subject = subjectsByToken.get(idToken);
            if (subject == null) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "유효하지 않은 Apple 토큰입니다.");
            }
            return new AppleIdentity(subject);
        }
    }
}
