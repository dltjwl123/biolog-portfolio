package com.biolog.biologserver.moderation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "moderation_cases",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_moderation_case_target",
                columnNames = {"target_type", "target_id"}
        )
)
public class ModerationCase {
    @jakarta.persistence.Version
    @Column(name = "row_version", nullable = false)
    private long rowVersion;

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 32)
    private ModerationTargetType targetType;

    @Column(name = "target_id", nullable = false, length = 64)
    private String targetId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ModerationStatus status;

    @Lob
    @Column(name = "snapshot_json", nullable = false)
    private String snapshotJson;

    @Column(name = "report_count", nullable = false)
    private int reportCount;

    @Column(name = "first_reported_at", nullable = false)
    private Instant firstReportedAt;

    @Column(name = "last_reported_at", nullable = false)
    private Instant lastReportedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ModerationCase() {
    }

    public static ModerationCase create(
            ModerationTargetType targetType,
            String targetId,
            String snapshotJson
    ) {
        ModerationCase moderationCase = new ModerationCase();
        moderationCase.id = UUID.randomUUID();
        moderationCase.targetType = targetType;
        moderationCase.targetId = targetId;
        moderationCase.status = ModerationStatus.OPEN;
        moderationCase.snapshotJson = snapshotJson;
        moderationCase.reportCount = 0;
        return moderationCase;
    }

    public void registerReport(Instant reportedAt) {
        reportCount += 1;
        if (firstReportedAt == null) {
            firstReportedAt = reportedAt;
        }
        lastReportedAt = reportedAt;
        if (status == ModerationStatus.DISMISSED) {
            status = ModerationStatus.OPEN;
        }
    }

    public void changeStatus(ModerationStatus nextStatus) {
        status = nextStatus;
    }

    public void anonymizeForRetention(String anonymizedSnapshotJson, Instant expiresAt) {
        targetId = "deleted:" + id;
        snapshotJson = anonymizedSnapshotJson;
        retentionExpiresAt = expiresAt;
        status = ModerationStatus.DELETED;
    }

    @Column(name = "retention_expires_at")
    private Instant retentionExpiresAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public ModerationTargetType getTargetType() { return targetType; }
    public String getTargetId() { return targetId; }
    public ModerationStatus getStatus() { return status; }
    public String getSnapshotJson() { return snapshotJson; }
    public int getReportCount() { return reportCount; }
    public Instant getFirstReportedAt() { return firstReportedAt; }
    public Instant getLastReportedAt() { return lastReportedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getRetentionExpiresAt() { return retentionExpiresAt; }
}
