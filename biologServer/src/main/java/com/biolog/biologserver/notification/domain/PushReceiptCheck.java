package com.biolog.biologserver.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "push_receipt_checks",
        indexes = @Index(
                name = "idx_push_receipt_check_next",
                columnList = "next_check_at"
        )
)
public class PushReceiptCheck {
    private static final Duration INITIAL_DELAY = Duration.ofMinutes(15);

    @Id
    private UUID id;

    @Column(name = "notification_id", nullable = false)
    private UUID notificationId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "push_token_id", nullable = false, updatable = false)
    private PushToken pushToken;

    @Column(name = "expo_push_token", nullable = false, length = 255)
    private String expoPushToken;

    @Column(name = "expo_ticket_id", nullable = false, unique = true, length = 255)
    private String expoTicketId;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;

    @Column(name = "next_check_at", nullable = false)
    private Instant nextCheckAt;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PushReceiptCheck() {
    }

    public static PushReceiptCheck create(
            UUID notificationId,
            PushToken pushToken,
            String expoTicketId,
            Instant sentAt
    ) {
        PushReceiptCheck check = new PushReceiptCheck();
        check.id = UUID.randomUUID();
        check.notificationId = notificationId;
        check.pushToken = pushToken;
        check.expoPushToken = pushToken.getExpoPushToken();
        check.expoTicketId = expoTicketId;
        check.sentAt = sentAt;
        check.nextCheckAt = sentAt.plus(INITIAL_DELAY);
        return check;
    }

    public void scheduleRetry(Instant now) {
        attemptCount += 1;
        nextCheckAt = now.plus(Duration.ofMinutes(15L * (attemptCount + 1)));
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getNotificationId() { return notificationId; }
    public PushToken getPushToken() { return pushToken; }
    public UUID getPushTokenId() { return pushToken.getId(); }
    public String getExpoPushToken() { return expoPushToken; }
    public String getExpoTicketId() { return expoTicketId; }
    public Instant getSentAt() { return sentAt; }
    public Instant getNextCheckAt() { return nextCheckAt; }
    public int getAttemptCount() { return attemptCount; }
    public Instant getCreatedAt() { return createdAt; }
}
