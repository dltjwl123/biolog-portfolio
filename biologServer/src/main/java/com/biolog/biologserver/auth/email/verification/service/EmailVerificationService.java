package com.biolog.biologserver.auth.email.verification.service;

import com.biolog.biologserver.auth.email.verification.config.EmailVerificationProperties;
import com.biolog.biologserver.auth.email.verification.domain.EmailVerification;
import com.biolog.biologserver.auth.email.verification.domain.EmailVerificationPurpose;
import com.biolog.biologserver.auth.email.verification.dto.EmailVerificationConfirmationResponse;
import com.biolog.biologserver.auth.email.verification.dto.EmailVerificationResponse;
import com.biolog.biologserver.auth.email.verification.repository.EmailVerificationRepository;
import com.biolog.biologserver.user.repository.UserRepository;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Locale;

@Service
public class EmailVerificationService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MAXIMUM_CODE_ATTEMPTS = 5;
    private static final Duration ACCOUNT_DELETION_CODE_COOLDOWN = Duration.ofMinutes(1);

    private final EmailVerificationRepository emailVerificationRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final EmailVerificationProperties properties;
    private final Cache<String, Boolean> accountDeletionCodeCooldowns = Caffeine.newBuilder()
            .expireAfterWrite(ACCOUNT_DELETION_CODE_COOLDOWN)
            .maximumSize(10_000)
            .build();

    public EmailVerificationService(
            EmailVerificationRepository emailVerificationRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            ObjectProvider<JavaMailSender> mailSenderProvider,
            EmailVerificationProperties properties
    ) {
        this.emailVerificationRepository = emailVerificationRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailSenderProvider = mailSenderProvider;
        this.properties = properties;
    }

    @Transactional
    public EmailVerificationResponse sendCode(String rawEmail) {
        return sendCode(rawEmail, EmailVerificationPurpose.EMAIL_SIGN_UP);
    }

    @Transactional
    public EmailVerificationResponse sendCode(
            String rawEmail,
            EmailVerificationPurpose purpose
    ) {
        String email = normalizeEmail(rawEmail);
        if (purpose == EmailVerificationPurpose.EMAIL_SIGN_UP
                && userRepository.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 사용 중인 이메일입니다.");
        }

        return createAndSendCode(email, purpose);
    }

    @Transactional
    public EmailVerificationResponse sendAccountDeletionCode(
            String rawNickname,
            String rawEmail
    ) {
        String nickname = normalizeNickname(rawNickname);
        String email = normalizeEmail(rawEmail);
        String cooldownKey = nickname + "\n" + email;
        if (accountDeletionCodeCooldowns.asMap().putIfAbsent(cooldownKey, true) != null) {
            return new EmailVerificationResponse(properties.expirationSeconds());
        }
        if (!userRepository.existsByNicknameAndRecoveryEmailAndDeletedAtIsNull(
                nickname,
                email
        )) {
            return new EmailVerificationResponse(properties.expirationSeconds());
        }
        return createAndSendCode(email, EmailVerificationPurpose.ACCOUNT_DELETION);
    }

    private EmailVerificationResponse createAndSendCode(
            String email,
            EmailVerificationPurpose purpose
    ) {
        String code = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        LocalDateTime expiresAt = LocalDateTime.now().plusSeconds(properties.expirationSeconds());
        EmailVerification verification = emailVerificationRepository.findByEmail(email)
                .map(existing -> {
                    existing.renew(passwordEncoder.encode(code), expiresAt, purpose);
                    return existing;
                })
                .orElseGet(() -> new EmailVerification(
                        email,
                        passwordEncoder.encode(code),
                        expiresAt,
                        purpose
                ));

        emailVerificationRepository.save(verification);
        sendEmail(email, code, purpose);
        return new EmailVerificationResponse(properties.expirationSeconds());
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public EmailVerificationConfirmationResponse confirmCode(String rawEmail, String code) {
        return confirmCode(rawEmail, code, EmailVerificationPurpose.EMAIL_SIGN_UP);
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public EmailVerificationConfirmationResponse confirmCode(
            String rawEmail,
            String code,
            EmailVerificationPurpose purpose
    ) {
        String email = normalizeEmail(rawEmail);
        EmailVerification verification = emailVerificationRepository.findByEmailForUpdate(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "인증 코드를 먼저 요청해주세요."));

        if (verification.isExpired(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "인증 시간이 만료되었습니다. 코드를 다시 요청해주세요.");
        }
        if (verification.hasReachedAttemptLimit(MAXIMUM_CODE_ATTEMPTS)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "인증 코드를 다시 요청해주세요.");
        }
        if (!verification.hasPurpose(purpose)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "인증 코드를 다시 요청해주세요.");
        }
        if (!passwordEncoder.matches(code, verification.getCodeHash())) {
            verification.recordFailedAttempt();
            emailVerificationRepository.saveAndFlush(verification);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "인증 코드가 올바르지 않습니다.");
        }

        verification.markVerified(LocalDateTime.now());
        return new EmailVerificationConfirmationResponse(true);
    }

    @Transactional(readOnly = true)
    public void requireVerified(String rawEmail) {
        requireVerified(rawEmail, EmailVerificationPurpose.EMAIL_SIGN_UP);
    }

    @Transactional(readOnly = true)
    public void requireVerified(String rawEmail, EmailVerificationPurpose purpose) {
        String email = normalizeEmail(rawEmail);
        boolean verified = emailVerificationRepository.findByEmail(email)
                .map(verification -> verification.isVerifiedFor(purpose))
                .orElse(false);
        if (!verified) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "이메일 인증을 완료해주세요.");
        }
    }

    @Transactional
    public void consumeVerified(String rawEmail, EmailVerificationPurpose purpose) {
        String email = normalizeEmail(rawEmail);
        EmailVerification verification = emailVerificationRepository.findByEmailForUpdate(email)
                .filter(found -> found.isVerifiedFor(purpose))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "이메일 인증을 완료해주세요."
                ));
        emailVerificationRepository.delete(verification);
    }

    private void sendEmail(
            String recipient,
            String code,
            EmailVerificationPurpose purpose
    ) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null || !StringUtils.hasText(properties.sender())) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "이메일 발송 설정이 완료되지 않았습니다.");
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(formatSender());
        if (StringUtils.hasText(properties.replyTo())) {
            message.setReplyTo(properties.replyTo());
        }
        message.setTo(recipient);
        boolean accountDeletion = purpose == EmailVerificationPurpose.ACCOUNT_DELETION;
        message.setSubject(accountDeletion ? "초록담 탈퇴 요청 인증 코드" : "초록담 이메일 인증 코드");
        message.setText(
                (accountDeletion ? "탈퇴 요청 인증 코드는 " : "인증 코드는 ")
                        + code
                        + "입니다.\n3분 안에 입력해주세요."
        );
        mailSender.send(message);
    }

    private String formatSender() {
        if (!StringUtils.hasText(properties.senderName())) {
            return properties.sender();
        }
        return properties.senderName() + " <" + properties.sender() + ">";
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeNickname(String nickname) {
        return nickname.trim();
    }
}
