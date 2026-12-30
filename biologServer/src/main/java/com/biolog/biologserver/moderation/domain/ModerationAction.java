package com.biolog.biologserver.moderation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "moderation_actions")
public class ModerationAction {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "case_id", nullable = false)
    private ModerationCase moderationCase;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", nullable = false, length = 16)
    private ModerationStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "next_status", nullable = false, length = 16)
    private ModerationStatus nextStatus;

    @Column(nullable = false, length = 64)
    private String actor;

    @Column(name = "request_id", nullable = false, length = 64)
    private String requestId;

    @Column(length = 500)
    private String note;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ModerationAction() {
    }

    public static ModerationAction create(
            ModerationCase moderationCase,
            ModerationStatus previousStatus,
            ModerationStatus nextStatus,
            UUID adminId,
            String requestId,
            String note
    ) {
        ModerationAction action = new ModerationAction();
        action.id = UUID.randomUUID();
        action.moderationCase = moderationCase;
        action.previousStatus = previousStatus;
        action.nextStatus = nextStatus;
        action.actor = "admin:" + java.util.Objects.requireNonNull(adminId, "관리자 ID가 필요합니다.");
        action.requestId = requestId;
        action.note = note == null || note.isBlank() ? null : note.trim();
        return action;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public ModerationStatus getPreviousStatus() { return previousStatus; }
    public ModerationStatus getNextStatus() { return nextStatus; }
    public String getActor() { return actor; }
    public String getRequestId() { return requestId; }
    public String getNote() { return note; }
    public Instant getCreatedAt() { return createdAt; }
}
