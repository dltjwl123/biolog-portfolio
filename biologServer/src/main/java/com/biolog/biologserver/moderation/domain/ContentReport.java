package com.biolog.biologserver.moderation.domain;

import com.biolog.biologserver.user.domain.User;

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
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "content_reports",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_content_report_case_reporter",
                columnNames = {"case_id", "reporter_id"}
        )
)
public class ContentReport {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "case_id", nullable = false)
    private ModerationCase moderationCase;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reporter_id")
    private User reporter;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ReportReason reason;

    @Column(length = 500)
    private String description;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ContentReport() {
    }

    public static ContentReport create(
            ModerationCase moderationCase,
            User reporter,
            ReportReason reason,
            String description
    ) {
        ContentReport report = new ContentReport();
        report.id = UUID.randomUUID();
        report.moderationCase = moderationCase;
        report.reporter = reporter;
        report.reason = reason;
        report.description = description == null || description.isBlank()
                ? null
                : description.trim();
        return report;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public ModerationCase getModerationCase() { return moderationCase; }
    public User getReporter() { return reporter; }
    public ReportReason getReason() { return reason; }
    public String getDescription() { return description; }
    public Instant getCreatedAt() { return createdAt; }
}
