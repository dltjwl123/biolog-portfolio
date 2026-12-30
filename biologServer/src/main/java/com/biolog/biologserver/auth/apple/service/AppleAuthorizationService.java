package com.biolog.biologserver.auth.apple.service;

import com.biolog.biologserver.auth.apple.client.AppleAuthorizationClient;
import com.biolog.biologserver.auth.apple.domain.AppleAuthorization;
import com.biolog.biologserver.auth.apple.repository.AppleAuthorizationRepository;
import com.biolog.biologserver.user.domain.SocialAccount;
import com.biolog.biologserver.user.domain.SocialProvider;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
public class AppleAuthorizationService {
    private static final Logger log = LoggerFactory.getLogger(AppleAuthorizationService.class);
    private final AppleAuthorizationRepository repository;
    private final AppleTokenCipher cipher;
    private final AppleAuthorizationClient client;
    private final TransactionTemplate transactions;
    private final UserRepository users;

    public AppleAuthorizationService(AppleAuthorizationRepository repository, AppleTokenCipher cipher,
                                     AppleAuthorizationClient client,
                                     TransactionTemplate transactions, UserRepository users) {
        this.repository = repository;
        this.cipher = cipher;
        this.client = client;
        this.transactions = transactions;
        this.users = users;
    }

    public void requireConfigured() {
        cipher.requireConfigured();
    }

    @Transactional
    public void requireLoginAllowed(String subject, Integer userId) {
        repository.findForUpdate(subject).ifPresent(authorization -> {
            if (authorization.getUserId() != null && !authorization.getUserId().equals(userId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "이 Apple 계정의 탈퇴 처리가 진행 중입니다. 잠시 후 다시 시도해주세요.");
            }
        });
        if (userId != null && !users.existsByIdAndDeletedAtIsNull(userId)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "탈퇴한 사용자입니다.");
        }
    }

    @Transactional
    public void store(String subject, String refreshToken, Integer userId) {
        AppleAuthorization authorization = repository.findForUpdate(subject)
                .orElseGet(() -> new AppleAuthorization(subject));
        if (authorization.getUserId() != null && !authorization.getUserId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "이 Apple 계정의 탈퇴 처리가 진행 중입니다. 잠시 후 다시 시도해주세요.");
        }
        authorization.replaceToken(cipher.encrypt(subject, refreshToken), userId,
                userId == null ? Instant.now().plus(24, ChronoUnit.HOURS) : null);
        repository.saveAndFlush(authorization);
    }

    @Transactional
    public void attach(String subject, Integer userId) {
        AppleAuthorization authorization = repository.findForUpdate(subject).orElseThrow(this::missingToken);
        if (authorization.getEncryptedRefreshToken() == null || authorization.getExpiresAt() == null
                || !authorization.getExpiresAt().isAfter(Instant.now()) || authorization.getUserId() != null) {
            throw missingToken();
        }
        authorization.attach(userId);
    }

    @Transactional
    public void requireDeletionToken(User user) {
        SocialAccount account = user.getSocialAccount();
        if (account != null && account.getProvider() == SocialProvider.APPLE.getValue()) {
            AppleAuthorization authorization = repository.findForUpdate(account.getProviderId())
                    .orElseThrow(this::missingToken);
            if (!user.getId().equals(authorization.getUserId())
                    || authorization.getEncryptedRefreshToken() == null) {
                throw missingToken();
            }
        }
    }

    @Transactional
    public void revokeForUser(Integer userId) {
        // deactivate() removes SocialAccount immediately; the stored user ID survives until cleanup.
        repository.findForUpdateByUserId(userId).ifPresent(this::revoke);
    }

    @Scheduled(fixedDelayString = "${app.retention.cleanup-delay-ms:3600000}")
    public void revokeAbandonedRegistrations() {
        for (String subject : repository.findExpiredSubjects(Instant.now())) {
            try {
                transactions.executeWithoutResult(status -> repository.findForUpdate(subject)
                        .filter(a -> a.getUserId() == null && a.getExpiresAt() != null
                                && a.getExpiresAt().isBefore(Instant.now()))
                        .ifPresent(a -> {
                            revoke(a);
                            repository.delete(a);
                        }));
            } catch (RuntimeException exception) {
                log.warn("완료되지 않은 Apple 가입 연결 해제에 실패하여 다음 정리 주기에 재시도합니다.");
            }
        }
    }

    private void revoke(AppleAuthorization authorization) {
        if (authorization.getEncryptedRefreshToken() != null) {
            client.revoke(cipher.decrypt(authorization.getSubject(), authorization.getEncryptedRefreshToken()));
            authorization.markRevoked();
        }
    }

    private ResponseStatusException missingToken() {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "Apple 로그인을 다시 진행한 뒤 요청해주세요.");
    }
}
