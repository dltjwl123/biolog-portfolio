package com.biolog.biologserver.auth.email.passwordreset.service;

import com.biolog.biologserver.auth.common.service.JwtService;
import com.biolog.biologserver.auth.email.passwordreset.config.PasswordResetProperties;
import com.biolog.biologserver.auth.email.passwordreset.domain.PasswordResetRequest;
import com.biolog.biologserver.auth.email.passwordreset.dto.PasswordResetCodeResponse;
import com.biolog.biologserver.auth.email.passwordreset.dto.PasswordResetConfirmationResponse;
import com.biolog.biologserver.auth.email.passwordreset.repository.PasswordResetRequestRepository;
import com.biolog.biologserver.auth.email.verification.config.EmailVerificationProperties;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Locale;

@Service
public class PasswordResetService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int PASSWORD_MAX_BYTES = 64;
    private static final int MAXIMUM_CODE_ATTEMPTS = 5;
    private static final Duration REQUEST_COOLDOWN = Duration.ofMinutes(1);

    private final PasswordResetRequestRepository passwordResetRequestRepository;
    private final UserRepository userRepository;
    private final com.biolog.biologserver.auth.common.service.TokenSessionStore sessions;
    private final PasswordEncoder passwordEncoder;
    private final PasswordResetMailService mailService;
    private final JwtService jwtService;
    private final EmailVerificationProperties emailProperties;
    private final PasswordResetProperties properties;
    private final Cache<String, Boolean> requestCooldowns = Caffeine.newBuilder()
            .expireAfterWrite(REQUEST_COOLDOWN)
            .maximumSize(10_000)
            .build();

    public PasswordResetService(
            PasswordResetRequestRepository passwordResetRequestRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            PasswordResetMailService mailService,
            JwtService jwtService,
            EmailVerificationProperties emailProperties,
            PasswordResetProperties properties,
            com.biolog.biologserver.auth.common.service.TokenSessionStore sessions
    ) {
        this.passwordResetRequestRepository = passwordResetRequestRepository;
        this.userRepository = userRepository;
        this.sessions = sessions;
        this.passwordEncoder = passwordEncoder;
        this.mailService = mailService;
        this.jwtService = jwtService;
        this.emailProperties = emailProperties;
        this.properties = properties;
    }

    @Transactional
    public PasswordResetCodeResponse requestCode(String rawEmail) {
        String email = normalizeEmail(rawEmail);
        if (requestCooldowns.asMap().putIfAbsent(email, true) != null) {
            return codeResponse();
        }

        String code = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        String codeHash = passwordEncoder.encode(code);
        userRepository.findByEmailAndDeletedAtIsNull(email)
                .filter(user -> user.getPassword() != null)
                .ifPresent(user -> createRequestAndSendCode(email, code, codeHash));
        return codeResponse();
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public PasswordResetConfirmationResponse confirmCode(String rawEmail, String code) {
        String email = normalizeEmail(rawEmail);
        PasswordResetRequest request = passwordResetRequestRepository
                .findFirstByEmailOrderByIdDesc(email)
                .orElseThrow(this::invalidCode);
        LocalDateTime now = LocalDateTime.now();
        if (request.isUsed()
                || request.isCodeExpired(now)
                || request.hasReachedAttemptLimit(MAXIMUM_CODE_ATTEMPTS)) {
            throw invalidCode();
        }
        if (!passwordEncoder.matches(code, request.getCodeHash())) {
            request.recordFailedAttempt();
            passwordResetRequestRepository.saveAndFlush(request);
            if (request.hasReachedAttemptLimit(MAXIMUM_CODE_ATTEMPTS)) {
                requestCooldowns.invalidate(email);
            }
            throw invalidCode();
        }

        request.markVerified(now);
        passwordResetRequestRepository.saveAndFlush(request);
        return new PasswordResetConfirmationResponse(
                jwtService.createPasswordResetToken(
                        request.getId(),
                        properties.tokenExpirationSeconds()
                )
        );
    }

    @Transactional
    public void resetPassword(String resetToken, String newPassword) {
        Integer requestId = jwtService.getPasswordResetRequestId(resetToken)
                .orElseThrow(this::invalidResetToken);
        PasswordResetRequest request = passwordResetRequestRepository.findById(requestId)
                .orElseThrow(this::invalidResetToken);
        LocalDateTime now = LocalDateTime.now();
        if (!request.isVerified()
                || request.isUsed()
                || request.isResetExpired(now, properties.tokenExpirationSeconds())) {
            throw invalidResetToken();
        }
        if (!isPasswordWithinLimit(newPassword)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "비밀번호는 UTF-8 기준 64바이트 이하로 입력해주세요."
            );
        }

        User user = userRepository.findByEmailAndDeletedAtIsNull(request.getEmail())
                .filter(foundUser -> foundUser.getPassword() != null)
                .orElseThrow(this::invalidResetToken);
        if (passwordEncoder.matches(newPassword, user.getPassword())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "새 비밀번호는 현재 비밀번호와 다르게 입력해주세요."
            );
        }

        user.changePassword(passwordEncoder.encode(newPassword));
        request.markUsed(now);
        userRepository.saveAndFlush(user);
        sessions.revokeAll("USER", user.getId().toString());
        passwordResetRequestRepository.saveAndFlush(request);
        mailService.sendResetCompleted(request.getEmail());
    }

    private void createRequestAndSendCode(
            String email,
            String code,
            String codeHash
    ) {
        LocalDateTime now = LocalDateTime.now();
        passwordResetRequestRepository.findAllByEmailAndUsedAtIsNull(email)
                .forEach(existing -> existing.invalidate(now));
        PasswordResetRequest request = new PasswordResetRequest(
                email,
                codeHash,
                now.plusSeconds(emailProperties.expirationSeconds())
        );
        passwordResetRequestRepository.saveAndFlush(request);
        mailService.sendResetCode(email, code);
    }

    private PasswordResetCodeResponse codeResponse() {
        return new PasswordResetCodeResponse(emailProperties.expirationSeconds());
    }

    private ResponseStatusException invalidCode() {
        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "인증 코드가 올바르지 않거나 만료되었습니다."
        );
    }

    private ResponseStatusException invalidResetToken() {
        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "비밀번호 재설정 인증이 만료되었습니다. 다시 시도해주세요."
        );
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private boolean isPasswordWithinLimit(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length <= PASSWORD_MAX_BYTES;
    }
}
