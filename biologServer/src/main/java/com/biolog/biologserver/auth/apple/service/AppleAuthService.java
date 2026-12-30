package com.biolog.biologserver.auth.apple.service;

import com.biolog.biologserver.auth.common.dto.AuthResponse;
import com.biolog.biologserver.auth.common.service.AuthSessionService;
import com.biolog.biologserver.auth.common.service.JwtService;
import com.biolog.biologserver.auth.apple.client.AppleTokenVerifier;
import com.biolog.biologserver.auth.apple.client.AppleAuthorizationClient;
import com.biolog.biologserver.auth.apple.config.AppleAuthProperties;
import com.biolog.biologserver.auth.apple.domain.AppleIdentity;
import com.biolog.biologserver.auth.apple.dto.AppleLoginResponse;
import com.biolog.biologserver.auth.email.verification.domain.EmailVerificationPurpose;
import com.biolog.biologserver.auth.email.verification.service.EmailVerificationService;
import com.biolog.biologserver.legal.domain.RegistrationSource;
import com.biolog.biologserver.legal.service.LegalTermService;
import com.biolog.biologserver.user.domain.SocialAccount;
import com.biolog.biologserver.user.domain.SocialAccountHistory;
import com.biolog.biologserver.user.domain.SocialProvider;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.domain.UserProfileDescription;
import com.biolog.biologserver.user.repository.SocialAccountHistoryRepository;
import com.biolog.biologserver.user.repository.SocialAccountRepository;
import com.biolog.biologserver.user.repository.UserRepository;
import com.biolog.biologserver.user.service.UserNicknamePolicy;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.Locale;
import java.util.List;

@Service
public class AppleAuthService {

    private final AppleLoginChallengeService challenges;
    private final AppleAuthorizationClient authorizationClient;
    private final AppleAuthorizationService authorizations;

    private final AppleTokenVerifier appleTokenVerifier;
    private final AppleAuthProperties properties;
    private final SocialAccountRepository socialAccountRepository;
    private final SocialAccountHistoryRepository socialAccountHistoryRepository;
    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final AuthSessionService authSessionService;
    private final UserNicknamePolicy nicknamePolicy;
    private final EmailVerificationService emailVerificationService;
    private final LegalTermService legalTermService;

    public AppleAuthService(
            AppleLoginChallengeService challenges,
            AppleAuthorizationClient authorizationClient,
            AppleAuthorizationService authorizations,
            AppleTokenVerifier appleTokenVerifier,
            AppleAuthProperties properties,
            SocialAccountRepository socialAccountRepository,
            SocialAccountHistoryRepository socialAccountHistoryRepository,
            UserRepository userRepository,
            JwtService jwtService,
            AuthSessionService authSessionService,
            UserNicknamePolicy nicknamePolicy,
            EmailVerificationService emailVerificationService,
            LegalTermService legalTermService
    ) {
        this.challenges = challenges;
        this.authorizationClient = authorizationClient;
        this.authorizations = authorizations;
        this.appleTokenVerifier = appleTokenVerifier;
        this.properties = properties;
        this.socialAccountRepository = socialAccountRepository;
        this.socialAccountHistoryRepository = socialAccountHistoryRepository;
        this.userRepository = userRepository;
        this.jwtService = jwtService;
        this.authSessionService = authSessionService;
        this.nicknamePolicy = nicknamePolicy;
        this.emailVerificationService = emailVerificationService;
        this.legalTermService = legalTermService;
    }

    @Transactional
    public AppleLoginResponse login(String idToken, String nonce, String authorizationCode) {
        AppleIdentity identity = appleTokenVerifier.verify(idToken, nonce);
        challenges.consume(nonce);
        Optional<SocialAccount> socialAccount = socialAccountRepository.findByProviderAndProviderId(
                SocialProvider.APPLE.getValue(),
                identity.subject()
        );

        if (socialAccount.isPresent()) {
            User user = socialAccount.get().getUser();
            if (user.getDeletedAt() != null) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "탈퇴한 사용자입니다.");
            }
            exchangeAndStore(identity, nonce, authorizationCode, user.getId());
            return authenticatedResponse(user);
        }

        exchangeAndStore(identity, nonce, authorizationCode, null);
        return AppleLoginResponse.registrationRequired(
                jwtService.createAppleRegistrationToken(
                        identity.subject(),
                        properties.registrationTokenExpirationSeconds()
                )
        );
    }

    @Transactional
    public AuthResponse completeRegistration(
            String registrationToken,
            String requestedNickname,
            String requestedDescription,
            String requestedRecoveryEmail,
            List<Long> acceptedTermIds
    ) {
        String appleSubject = jwtService.getAppleRegistrationSubject(registrationToken)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "유효하지 않거나 만료된 Apple 가입 토큰입니다."
                ));
        String description = UserProfileDescription.normalize(requestedDescription);
        if (socialAccountRepository.existsByProviderAndProviderId(
                SocialProvider.APPLE.getValue(), appleSubject)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 가입된 Apple 계정입니다.");
        }
        String recoveryEmail = normalizeEmail(requestedRecoveryEmail);
        emailVerificationService.requireVerified(
                recoveryEmail,
                EmailVerificationPurpose.RECOVERY_EMAIL_REGISTRATION
        );
        String nickname = nicknamePolicy.normalizeAndRequireAvailable(requestedNickname);
        User user = User.socialUser(nickname, description, recoveryEmail);
        SocialAccount socialAccount = new SocialAccount(
                user,
                SocialProvider.APPLE,
                appleSubject
        );

        try {
            User savedUser = userRepository.saveAndFlush(user);
            authorizations.attach(appleSubject, savedUser.getId());
            legalTermService.recordRequiredAcceptances(
                    savedUser,
                    acceptedTermIds,
                    RegistrationSource.APPLE
            );
            socialAccountHistoryRepository.saveAndFlush(
                    SocialAccountHistory.connected(socialAccount)
            );
            emailVerificationService.consumeVerified(
                    recoveryEmail,
                    EmailVerificationPurpose.RECOVERY_EMAIL_REGISTRATION
            );
            return authResponse(savedUser);
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "이미 가입된 Apple 계정이거나 사용 중인 닉네임입니다."
            );
        }
    }

    private void exchangeAndStore(AppleIdentity identity, String nonce, String code, Integer userId) {
        authorizations.requireLoginAllowed(identity.subject(), userId);
        authorizations.requireConfigured();
        AppleAuthorizationClient.Tokens tokens = authorizationClient.exchange(code);
        AppleIdentity exchangedIdentity = appleTokenVerifier.verify(tokens.idToken(), nonce);
        if (!identity.subject().equals(exchangedIdentity.subject())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Apple 인증 정보가 일치하지 않습니다.");
        }
        authorizations.store(identity.subject(), tokens.refreshToken(), userId);
    }

    private AppleLoginResponse authenticatedResponse(User user) {
        return AppleLoginResponse.authenticated(authResponse(user));
    }

    private AuthResponse authResponse(User user) {
        return authSessionService.createSession(user);
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
