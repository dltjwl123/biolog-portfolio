package com.biolog.biologserver.notification.domain;

import com.biolog.biologserver.observation.domain.Observation;
import com.biolog.biologserver.communityidentification.domain.CommunityIdentificationOpinion;
import com.biolog.biologserver.user.domain.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "notifications",
        indexes = @Index(
                name = "idx_notification_recipient_created",
                columnList = "recipient_id, created_at, id"
        ),
        uniqueConstraints = @UniqueConstraint(
                name = "uk_notification_identification_opinion",
                columnNames = "identification_opinion_id"
        )
)
public class Notification {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_id", nullable = false)
    private User recipient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_id")
    private User actor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "observation_id")
    private Observation observation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "identification_opinion_id")
    private CommunityIdentificationOpinion identificationOpinion;

    @Column(name = "opinion_species_name", nullable = false, length = 255)
    private String opinionSpeciesName;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "read_at")
    private Instant readAt;

    protected Notification() {
    }

    public static Notification identificationOpinion(
            User recipient,
            User actor,
            Observation observation,
            CommunityIdentificationOpinion identificationOpinion,
            String opinionSpeciesName
    ) {
        Notification notification = new Notification();
        notification.id = UUID.randomUUID();
        notification.recipient = recipient;
        notification.actor = actor;
        notification.observation = observation;
        notification.identificationOpinion = identificationOpinion;
        notification.opinionSpeciesName = opinionSpeciesName;
        return notification;
    }

    public void markRead() {
        if (readAt == null) {
            readAt = Instant.now();
        }
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public User getRecipient() { return recipient; }
    public User getActor() { return actor; }
    public Observation getObservation() { return observation; }
    public CommunityIdentificationOpinion getIdentificationOpinion() { return identificationOpinion; }
    public String getOpinionSpeciesName() { return opinionSpeciesName; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getReadAt() { return readAt; }
}
