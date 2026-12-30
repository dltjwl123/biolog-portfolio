package com.biolog.biologserver.notification.service;

import com.biolog.biologserver.notification.client.ExpoPushClient;
import com.biolog.biologserver.notification.client.dto.ExpoPushReceipt;
import com.biolog.biologserver.notification.client.dto.ExpoPushReceiptResponse;
import com.biolog.biologserver.notification.domain.PushReceiptCheck;
import com.biolog.biologserver.notification.repository.PushReceiptCheckRepository;
import com.biolog.biologserver.notification.repository.PushTokenRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class PushReceiptCheckService {
    private static final Logger LOGGER = LoggerFactory.getLogger(PushReceiptCheckService.class);
    private static final int MAX_CHECK_ATTEMPTS = 3;

    private final PushReceiptCheckRepository pushReceiptCheckRepository;
    private final PushTokenRepository pushTokenRepository;
    private final ExpoPushClient expoPushClient;

    public PushReceiptCheckService(
            PushReceiptCheckRepository pushReceiptCheckRepository,
            PushTokenRepository pushTokenRepository,
            ExpoPushClient expoPushClient
    ) {
        this.pushReceiptCheckRepository = pushReceiptCheckRepository;
        this.pushTokenRepository = pushTokenRepository;
        this.expoPushClient = expoPushClient;
    }

    @Scheduled(
            fixedDelayString = "${app.notifications.receipt-check-interval-ms:60000}",
            initialDelayString = "${app.notifications.receipt-check-initial-delay-ms:60000}"
    )
    public void checkPendingReceipts() {
        Instant checkedAt = Instant.now();
        List<PushReceiptCheck> checks = pushReceiptCheckRepository
                .findTop1000ByNextCheckAtLessThanEqualOrderByNextCheckAtAsc(checkedAt);
        if (checks.isEmpty()) {
            return;
        }

        ExpoPushReceiptResponse response;
        try {
            response = expoPushClient.getReceipts(checks.stream()
                    .map(PushReceiptCheck::getExpoTicketId)
                    .toList());
        } catch (RestClientException exception) {
            LOGGER.warn("Expo push receipt request failed", exception);
            checks.forEach(check -> retryOrDiscard(check, checkedAt));
            return;
        }

        if (response != null && response.errors() != null) {
            response.errors().forEach(error -> LOGGER.warn(
                    "Expo push receipt service error: code={}, message={}",
                    error.code(),
                    error.message()
            ));
        }

        Map<String, ExpoPushReceipt> receipts = response == null || response.data() == null
                ? Map.of()
                : response.data();
        Set<UUID> removedPushTokenIds = new HashSet<>();
        for (PushReceiptCheck check : checks) {
            UUID pushTokenId = check.getPushTokenId();
            if (removedPushTokenIds.contains(pushTokenId)) {
                continue;
            }
            ExpoPushReceipt receipt = receipts.get(check.getExpoTicketId());
            if (receipt == null) {
                retryOrDiscard(check, checkedAt);
                continue;
            }

            if ("ok".equals(receipt.status())) {
                pushReceiptCheckRepository.delete(check);
            } else if (receipt.isDeviceNotRegistered()) {
                int deletedTokenCount = pushTokenRepository.deleteIfNotRegisteredAfter(
                        pushTokenId,
                        check.getExpoPushToken(),
                        check.getSentAt()
                );
                if (deletedTokenCount > 0) {
                    removedPushTokenIds.add(pushTokenId);
                } else {
                    pushReceiptCheckRepository.delete(check);
                }
            } else {
                LOGGER.warn(
                        "Expo push receipt failed: notification={}, ticket={}, error={}, message={}",
                        check.getNotificationId(),
                        check.getExpoTicketId(),
                        receipt.details() == null ? null : receipt.details().error(),
                        receipt.message()
                );
                pushReceiptCheckRepository.delete(check);
            }
        }
    }

    private void retryOrDiscard(PushReceiptCheck check, Instant checkedAt) {
        if (check.getAttemptCount() >= MAX_CHECK_ATTEMPTS - 1) {
            LOGGER.warn(
                    "Expo push receipt remained unavailable: notification={}, ticket={}",
                    check.getNotificationId(),
                    check.getExpoTicketId()
            );
            pushReceiptCheckRepository.delete(check);
            return;
        }

        check.scheduleRetry(checkedAt);
        pushReceiptCheckRepository.save(check);
    }
}
