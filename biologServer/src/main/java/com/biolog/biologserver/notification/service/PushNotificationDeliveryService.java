package com.biolog.biologserver.notification.service;

import com.biolog.biologserver.notification.client.ExpoPushClient;
import com.biolog.biologserver.notification.client.dto.ExpoPushMessage;
import com.biolog.biologserver.notification.client.dto.ExpoPushResponse;
import com.biolog.biologserver.notification.client.dto.ExpoPushTicket;
import com.biolog.biologserver.notification.domain.PushReceiptCheck;
import com.biolog.biologserver.notification.domain.PushToken;
import com.biolog.biologserver.notification.event.IdentificationOpinionNotificationCreatedEvent;
import com.biolog.biologserver.notification.repository.PushReceiptCheckRepository;
import com.biolog.biologserver.notification.repository.PushTokenRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestClientException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PushNotificationDeliveryService {
    private static final Logger LOGGER = LoggerFactory.getLogger(
            PushNotificationDeliveryService.class
    );
    private static final String CHANNEL_ID = "identification-opinions";

    private final PushTokenRepository pushTokenRepository;
    private final PushReceiptCheckRepository pushReceiptCheckRepository;
    private final ExpoPushClient expoPushClient;

    public PushNotificationDeliveryService(
            PushTokenRepository pushTokenRepository,
            PushReceiptCheckRepository pushReceiptCheckRepository,
            ExpoPushClient expoPushClient
    ) {
        this.pushTokenRepository = pushTokenRepository;
        this.pushReceiptCheckRepository = pushReceiptCheckRepository;
        this.expoPushClient = expoPushClient;
    }

    @Async("pushNotificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void deliver(IdentificationOpinionNotificationCreatedEvent event) {
        List<PushToken> tokens = pushTokenRepository.findAllByUserId(event.recipientId());
        if (tokens.isEmpty()) {
            return;
        }

        List<ExpoPushMessage> messages = tokens.stream()
                .map(token -> message(token.getExpoPushToken(), event))
                .toList();
        Instant sentAt = Instant.now();
        try {
            ExpoPushResponse response = expoPushClient.send(messages);
            processTickets(tokens, response, event.notificationId(), sentAt);
        } catch (RestClientException exception) {
            LOGGER.warn(
                    "Expo push delivery request failed for notification {}",
                    event.notificationId(),
                    exception
            );
        } catch (RuntimeException exception) {
            LOGGER.error(
                    "Unexpected push delivery failure for notification {}",
                    event.notificationId(),
                    exception
            );
        }
    }

    private ExpoPushMessage message(
            String token,
            IdentificationOpinionNotificationCreatedEvent event
    ) {
        return new ExpoPushMessage(
                token,
                "새 동정 의견",
                event.actorNickname() + "님이 내 관찰에 "
                        + event.opinionSpeciesName() + "(으)로 동정 의견을 남겼어요.",
                "default",
                CHANNEL_ID,
                Map.of(
                        "type", "IDENTIFICATION_OPINION",
                        "notificationId", event.notificationId().toString(),
                        "observationId", event.observationId().toString(),
                        "opinionId", event.opinionId().toString()
                )
        );
    }

    private void processTickets(
            List<PushToken> tokens,
            ExpoPushResponse response,
            UUID notificationId,
            Instant sentAt
    ) {
        if (response == null) {
            LOGGER.warn("Expo push service returned an empty ticket response");
            return;
        }

        if (response.errors() != null && !response.errors().isEmpty()) {
            response.errors().forEach(error -> LOGGER.warn(
                    "Expo push service error: code={}, message={}",
                    error.code(),
                    error.message()
            ));
        }

        if (response.data() == null) {
            LOGGER.warn("Expo push service returned an empty ticket response");
            return;
        }

        List<ExpoPushTicket> tickets = response.data();
        if (tickets.size() != tokens.size()) {
            LOGGER.warn(
                    "Expo push ticket count mismatch: requested={}, received={}",
                    tokens.size(),
                    tickets.size()
            );
        }

        int resultCount = Math.min(tokens.size(), tickets.size());
        List<PushReceiptCheck> receiptChecks = new ArrayList<>();
        for (int index = 0; index < resultCount; index++) {
            ExpoPushTicket ticket = tickets.get(index);
            PushToken token = tokens.get(index);
            if (ticket.isDeviceNotRegistered()) {
                pushTokenRepository.deleteIfNotRegisteredAfter(
                        token.getId(),
                        token.getExpoPushToken(),
                        sentAt
                );
            } else if ("ok".equals(ticket.status()) && ticket.id() != null
                    && !ticket.id().isBlank()) {
                receiptChecks.add(PushReceiptCheck.create(
                        notificationId,
                        token,
                        ticket.id(),
                        sentAt
                ));
            } else if ("ok".equals(ticket.status())) {
                LOGGER.warn(
                        "Expo accepted a push notification without a ticket id for notification {}",
                        notificationId
                );
            } else if (!"ok".equals(ticket.status())) {
                LOGGER.warn(
                        "Expo rejected a push notification: status={}, error={}, message={}",
                        ticket.status(),
                        ticket.details() == null ? null : ticket.details().error(),
                        ticket.message()
                );
            }
        }

        if (!receiptChecks.isEmpty()) {
            pushReceiptCheckRepository.saveAll(receiptChecks);
        }
    }
}
