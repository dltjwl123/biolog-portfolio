package com.biolog.biologserver.notification.service;

import com.biolog.biologserver.communityidentification.domain.CommunityIdentificationOpinion;
import com.biolog.biologserver.notification.domain.Notification;
import com.biolog.biologserver.notification.dto.NotificationResponse;
import com.biolog.biologserver.notification.dto.NotificationsResponse;
import com.biolog.biologserver.notification.dto.UnreadNotificationCountResponse;
import com.biolog.biologserver.notification.event.IdentificationOpinionNotificationCreatedEvent;
import com.biolog.biologserver.notification.repository.NotificationRepository;
import com.biolog.biologserver.observation.domain.Observation;
import com.biolog.biologserver.user.domain.User;

import org.springframework.data.domain.PageRequest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

@Service
public class NotificationService {
    private static final int PAGE_SIZE = 20;
    private static final int QUERY_SIZE = PAGE_SIZE + 1;
    private static final int MAX_CURSOR_LENGTH = 512;

    private final NotificationRepository notificationRepository;
    private final ApplicationEventPublisher eventPublisher;

    public NotificationService(
            NotificationRepository notificationRepository,
            ApplicationEventPublisher eventPublisher
    ) {
        this.notificationRepository = notificationRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public void createIdentificationOpinionNotification(
            CommunityIdentificationOpinion opinion
    ) {
        Observation observation = opinion.getObservation();
        User recipient = observation.getUser();
        User actor = opinion.getUser();
        if (recipient.getId().equals(actor.getId())) {
            return;
        }
        if (notificationRepository.existsByIdentificationOpinion_Id(opinion.getId())) {
            return;
        }
        Notification notification = notificationRepository.save(Notification.identificationOpinion(
                recipient,
                actor,
                observation,
                opinion,
                opinion.getKoreanName() == null || opinion.getKoreanName().isBlank()
                        ? opinion.getScientificName()
                        : opinion.getKoreanName()
        ));
        eventPublisher.publishEvent(new IdentificationOpinionNotificationCreatedEvent(
                notification.getId(),
                recipient.getId(),
                observation.getId(),
                opinion.getId(),
                actor.getPublicNickname(),
                notification.getOpinionSpeciesName()
        ));
    }

    @Transactional(readOnly = true)
    public NotificationsResponse findAll(Integer recipientId, String encodedCursor) {
        NotificationCursor cursor = decodeCursor(encodedCursor);
        List<Notification> queried = notificationRepository.findPage(
                recipientId,
                cursor != null,
                cursor == null ? null : cursor.createdAt(),
                cursor == null ? null : cursor.notificationId(),
                PageRequest.of(0, QUERY_SIZE)
        );
        boolean hasNextPage = queried.size() > PAGE_SIZE;
        List<Notification> page = hasNextPage
                ? queried.subList(0, PAGE_SIZE)
                : queried;
        return new NotificationsResponse(
                page.stream().map(NotificationResponse::from).toList(),
                hasNextPage ? encodeCursor(page.getLast()) : null,
                notificationRepository.countByRecipientIdAndReadAtIsNull(recipientId)
        );
    }

    @Transactional(readOnly = true)
    public UnreadNotificationCountResponse countUnread(Integer recipientId) {
        return new UnreadNotificationCountResponse(
                notificationRepository.countByRecipientIdAndReadAtIsNull(recipientId)
        );
    }

    @Transactional
    public NotificationResponse markRead(UUID notificationId, Integer recipientId) {
        Notification notification = notificationRepository
                .findByIdAndRecipientId(notificationId, recipientId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "알림을 찾을 수 없습니다."
                ));
        notification.markRead();
        return NotificationResponse.from(notification);
    }

    @Transactional
    public void markAllRead(Integer recipientId) {
        notificationRepository.markAllRead(recipientId, Instant.now());
    }

    private String encodeCursor(Notification notification) {
        String value = notification.getCreatedAt() + "\n" + notification.getId();
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private NotificationCursor decodeCursor(String encodedCursor) {
        if (encodedCursor == null) {
            return null;
        }
        if (encodedCursor.isBlank() || encodedCursor.length() > MAX_CURSOR_LENGTH) {
            throw invalidCursor();
        }
        try {
            String decoded = new String(
                    Base64.getUrlDecoder().decode(encodedCursor),
                    StandardCharsets.UTF_8
            );
            String[] parts = decoded.split("\\n", -1);
            if (parts.length != 2) {
                throw invalidCursor();
            }
            return new NotificationCursor(
                    Instant.parse(parts[0]),
                    UUID.fromString(parts[1])
            );
        } catch (IllegalArgumentException | DateTimeParseException exception) {
            throw invalidCursor();
        }
    }

    private static ResponseStatusException invalidCursor() {
        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "유효한 알림 페이지 커서가 필요합니다."
        );
    }

    private record NotificationCursor(Instant createdAt, UUID notificationId) {
    }
}
