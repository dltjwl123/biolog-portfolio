package com.biolog.biologserver.auth.google.service;

import com.biolog.biologserver.auth.common.dto.AuthResponse;
import com.biolog.biologserver.auth.common.service.AuthSessionService;
import com.biolog.biologserver.auth.common.service.JwtService;
import com.biolog.biologserver.auth.google.client.GoogleTokenVerifier;
import com.biolog.biologserver.auth.google.config.GoogleAuthProperties;
import com.biolog.biologserver.auth.google.domain.GoogleIdentity;
import com.biolog.biologserver.auth.google.dto.GoogleLoginResponse;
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
public class GoogleAuthService {

    private final GoogleTokenVerifier googleTokenVerifier;
    private final GoogleAuthProperties properties;
    private final SocialAccountRepository socialAccountRepository;
    private final SocialAccountHistoryRepository socialAccountHistoryRepository;
    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final AuthSessionService authSessionService;
    private final UserNicknamePolicy nicknamePolicy;
    private final EmailVerificationService emailVerificationService;
    private final LegalTermService legalTermService;

    public GoogleAuthService(
            GoogleTokenVerifier googleTokenVerifier,
            GoogleAuthProperties properties,
            SocialAccountRepository socialAccountRepository,
            SocialAccountHistoryRepository socialAccountHistoryRepository,
            UserRepository userRepository,
            JwtService jwtService,
            AuthSessionService authSessionService,
            UserNicknamePolicy nicknamePolicy,
            EmailVerificationService emailVerificationService,
            LegalTermService legalTermService
    ) {
        this.googleTokenVerifier = googleTokenVerifier;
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
    public GoogleLoginResponse login(String idToken) {
        GoogleIdentity identity = googleTokenVerifier.verify(idToken);
        Optional<SocialAccount> socialAccount = socialAccountRepository.findByProviderAndProviderId(
                SocialProvider.GOOGLE.getValue(),
                identity.subject()
        );

        if (socialAccount.isPresent()) {
            User user = socialAccount.get().getUser();
            if (user.getDeletedAt() != null) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "탈퇴한 사용자입니다.");
            }
            return authenticatedResponse(user);
        }

        return GoogleLoginResponse.registrationRequired(
                jwtService.createGoogleRegistrationToken(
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
        String googleSubject = jwtService.getGoogleRegistrationSubject(registrationToken)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "유효하지 않거나 만료된 Google 가입 토큰입니다."
                ));
        String description = UserProfileDescription.normalize(requestedDescription);
        if (socialAccountRepository.existsByProviderAndProviderId(
                SocialProvider.GOOGLE.getValue(), googleSubject)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 가입된 Google 계정입니다.");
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
                SocialProvider.GOOGLE,
                googleSubject
        );

        try {
            User savedUser = userRepository.saveAndFlush(user);
            legalTermService.recordRequiredAcceptances(
                    savedUser,
                    acceptedTermIds,
                    RegistrationSource.GOOGLE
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
                    "이미 가입된 Google 계정이거나 사용 중인 닉네임입니다."
            );
        }
    }

    private GoogleLoginResponse authenticatedResponse(User user) {
        return GoogleLoginResponse.authenticated(authResponse(user));
    }

    private AuthResponse authResponse(User user) {
        return authSessionService.createSession(user);
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
