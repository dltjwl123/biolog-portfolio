package com.biolog.biologserver.auth.email.service;

import com.biolog.biologserver.auth.common.dto.AuthResponse;
import com.biolog.biologserver.auth.common.service.AuthSessionService;
import com.biolog.biologserver.auth.email.dto.EmailLoginRequest;
import com.biolog.biologserver.auth.email.dto.EmailSignUpRequest;
import com.biolog.biologserver.auth.email.verification.domain.EmailVerificationPurpose;
import com.biolog.biologserver.auth.email.verification.service.EmailVerificationService;
import com.biolog.biologserver.legal.domain.RegistrationSource;
import com.biolog.biologserver.legal.service.LegalTermService;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.domain.UserProfileDescription;
import com.biolog.biologserver.user.repository.UserRepository;
import com.biolog.biologserver.user.service.UserNicknamePolicy;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Service
public class EmailAuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthSessionService authSessionService;
    private final EmailVerificationService emailVerificationService;
    private final UserNicknamePolicy nicknamePolicy;
    private final LegalTermService legalTermService;

    public EmailAuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuthSessionService authSessionService,
            EmailVerificationService emailVerificationService,
            UserNicknamePolicy nicknamePolicy,
            LegalTermService legalTermService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authSessionService = authSessionService;
        this.emailVerificationService = emailVerificationService;
        this.nicknamePolicy = nicknamePolicy;
        this.legalTermService = legalTermService;
    }

    @Transactional
    public AuthResponse signUp(EmailSignUpRequest request) {
        String email = normalizeEmail(request.email());
        String description = UserProfileDescription.normalize(request.description());

        if (!isPasswordWithinLimit(request.password())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "비밀번호는 UTF-8 기준 64바이트 이하로 입력해주세요.");
        }

        if (userRepository.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 사용 중인 이메일입니다.");
        }
        emailVerificationService.requireVerified(email);
        String nickname = nicknamePolicy.normalizeAndRequireAvailable(request.nickname());
        try {
            User user = userRepository.saveAndFlush(User.emailUser(
                    email,
                    passwordEncoder.encode(request.password()),
                    nickname,
                    description
            ));
            legalTermService.recordRequiredAcceptances(
                    user,
                    request.acceptedTermIds(),
                    RegistrationSource.EMAIL
            );
            emailVerificationService.consumeVerified(
                    email,
                    EmailVerificationPurpose.EMAIL_SIGN_UP
            );
            return authSessionService.createSession(user);
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "이미 사용 중인 이메일이거나 닉네임입니다."
            );
        }
    }

    @Transactional
    public AuthResponse login(EmailLoginRequest request) {
        if (!isPasswordWithinLimit(request.password())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다.");
        }

        User user = userRepository.findByEmailAndDeletedAtIsNull(normalizeEmail(request.email()))
                .filter(foundUser -> passwordEncoder.matches(request.password(), foundUser.getPassword()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."));

        return authSessionService.createSession(user);
    }

    @Transactional(readOnly = true)
    public boolean isEmailAvailable(String email) {
        return !userRepository.existsByEmail(normalizeEmail(email));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private boolean isPasswordWithinLimit(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length <= 64;
    }
}
