package com.biolog.biologserver.accountdeletion.service;

import com.biolog.biologserver.auth.apple.service.AppleAuthorizationService;
import com.biolog.biologserver.accountdeletion.domain.AccountDeletionRequest;
import com.biolog.biologserver.accountdeletion.domain.AccountDeletionStatus;
import com.biolog.biologserver.accountdeletion.repository.AccountDeletionCleanupRepository;
import com.biolog.biologserver.accountdeletion.repository.AccountDeletionRequestRepository;
import com.biolog.biologserver.admin.repository.UserSanctionRepository;
import com.biolog.biologserver.auth.common.service.TokenSessionStore;
import com.biolog.biologserver.catalog.service.PublicCatalogService;
import com.biolog.biologserver.moderation.repository.ModerationCaseRepository;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class UserDeletionService {
    private static final Logger log = LoggerFactory.getLogger(UserDeletionService.class);
    private static final String ANONYMIZED_SNAPSHOT = "{\"deletedAccount\":true}";

    private final UserRepository userRepository;
    private final AppleAuthorizationService appleAuthorizations;
    private final AccountDeletionRequestRepository deletionRequestRepository;
    private final UserObjectStorageCleaner storageCleaner;
    private final AccountDeletionCleanupRepository cleanupRepository;
    private final UserSanctionRepository sanctionRepository;
    private final TokenSessionStore sessions;
    private final TransactionTemplate transactionTemplate;
    private final ModerationCaseRepository moderationCaseRepository;
    private final PublicCatalogService publicCatalogService;

    public UserDeletionService(
            UserRepository userRepository,
            AppleAuthorizationService appleAuthorizations,
            AccountDeletionRequestRepository deletionRequestRepository,
            UserObjectStorageCleaner storageCleaner,
            AccountDeletionCleanupRepository cleanupRepository,
            UserSanctionRepository sanctionRepository,
            TokenSessionStore sessions,
            TransactionTemplate transactionTemplate,
            ModerationCaseRepository moderationCaseRepository,
            PublicCatalogService publicCatalogService
    ) {
        this.userRepository = userRepository;
        this.appleAuthorizations = appleAuthorizations;
        this.deletionRequestRepository = deletionRequestRepository;
        this.storageCleaner = storageCleaner;
        this.cleanupRepository = cleanupRepository;
        this.sanctionRepository = sanctionRepository;
        this.sessions = sessions;
        this.transactionTemplate = transactionTemplate;
        this.moderationCaseRepository = moderationCaseRepository;
        this.publicCatalogService = publicCatalogService;
    }

    public void requestDeletion(Integer userId, String confirmationNickname) {
        requestDeletion(userId, confirmationNickname, null, null);
    }

    public UUID requestAdminDeletion(Integer userId, String confirmationNickname, String actor, String reason) {
        return requestDeletion(userId, confirmationNickname, actor, reason);
    }

    private UUID requestDeletion(Integer userId, String confirmationNickname, String actor, String reason) {
        UUID requestId = transactionTemplate.execute(status -> {
            User user = userRepository.findByIdAndDeletedAtIsNull(userId)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "사용자를 찾을 수 없습니다."
                    ));
            if (!user.getPublicNickname().equals(confirmationNickname)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "닉네임이 일치하지 않습니다.");
            }
            if (actor == null) {
                appleAuthorizations.requireDeletionToken(user);
            }
            user.deactivate();
            userRepository.saveAndFlush(user);
            AccountDeletionRequest deletionRequest = deletionRequestRepository.saveAndFlush(
                    AccountDeletionRequest.pending(userId, Instant.now())
            );
            sessions.revokeAll("USER", userId.toString());
            if (actor != null) {
                sanctionRepository.insert(UUID.randomUUID(), userId, actor, "DELETE", reason.trim(), deletionRequest.getId(), Instant.now());
            }
            return deletionRequest.getId();
        });
        if (requestId != null) {
            process(requestId);
        }
        return requestId;
    }

    @Scheduled(fixedDelayString = "${app.account-deletion.retry-delay-ms:3600000}")
    public void retryPendingRequests() {
        List<UUID> requestIds = deletionRequestRepository.findProcessableIds(
                AccountDeletionStatus.PENDING,
                AccountDeletionStatus.PROCESSING,
                Instant.now().minus(1, ChronoUnit.HOURS)
        );
        requestIds.forEach(this::process);
    }

    @Scheduled(fixedDelayString = "${app.retention.cleanup-delay-ms:3600000}")
    public void purgeExpiredRecords() {
        Instant now = Instant.now();
        Instant authenticationCutoff = now.minus(24, ChronoUnit.HOURS);
        transactionTemplate.executeWithoutResult(status -> {
            cleanupRepository.purgeExpiredRecords(authenticationCutoff, now);
            sanctionRepository.deleteExpired(now);
            deletionRequestRepository.deleteByExpiresAtBefore(now);
        });
    }

    private void process(UUID requestId) {
        ClaimedRequest claim = transactionTemplate.execute(status -> claim(requestId));
        if (claim == null) {
            return;
        }
        Integer userId = claim.userId();
        try {
            appleAuthorizations.revokeForUser(userId);
            storageCleaner.deleteAllForUser(userId, requestId, claim.attempt());
            transactionTemplate.executeWithoutResult(status -> finish(requestId, userId));
        } catch (RuntimeException exception) {
            transactionTemplate.executeWithoutResult(status -> deletionRequestRepository
                    .findById(requestId)
                    .ifPresent(AccountDeletionRequest::returnToPending));
            log.error("account_cleanup_failed requestId={} exceptionType={} stack={}",
                    requestId, exception.getClass().getSimpleName(), java.util.Arrays.toString(exception.getStackTrace()));
        }
    }

    private record ClaimedRequest(Integer userId, int attempt) {}

    private ClaimedRequest claim(UUID requestId) {
        Instant now = Instant.now();
        return deletionRequestRepository.findClaimableForUpdate(
                        requestId,
                        AccountDeletionStatus.PENDING,
                        AccountDeletionStatus.PROCESSING,
                        now.minus(1, ChronoUnit.HOURS)
                )
                .map(request -> {
                    request.startProcessing(now);
                    return new ClaimedRequest(request.getUserId(), request.getAttemptCount());
                })
                .orElse(null);
    }

    private void finish(UUID requestId, Integer userId) {
        Instant now = Instant.now();
        Instant moderationExpiry = now.plus(3 * 365L, ChronoUnit.DAYS);
        AccountDeletionRequest deletionRequest = deletionRequestRepository.findById(requestId)
                .orElseThrow(() -> new IllegalStateException("계정 삭제 요청을 찾을 수 없습니다."));
        List<UUID> moderationCaseIds = cleanupRepository.findModerationCaseIdsForUser(userId);
        moderationCaseRepository.findAllById(moderationCaseIds).forEach(moderationCase ->
                moderationCase.anonymizeForRetention(ANONYMIZED_SNAPSHOT, moderationExpiry)
        );
        moderationCaseRepository.flush();
        moderationCaseIds.forEach(cleanupRepository::anonymizeReportsForCase);
        cleanupRepository.anonymizeReportsByReporter(userId);
        cleanupRepository.deletePushReceiptChecksForUser(userId);
        deletionRequest.complete(now, now.plus(365, ChronoUnit.DAYS));
        deletionRequestRepository.saveAndFlush(deletionRequest);
        sanctionRepository.anonymizeForUser(userId, moderationExpiry);
        sessions.deleteAll("USER", userId.toString());
        userRepository.deleteById(userId);
        userRepository.flush();
        publicCatalogService.invalidateCacheAfterCommit();
    }
}
