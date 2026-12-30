package com.biolog.biologserver.communityidentification.domain;

import com.biolog.biologserver.observation.domain.Observation;
import com.biolog.biologserver.taxonomy.dto.TaxonResponse;
import com.biolog.biologserver.user.domain.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "community_identification_opinions",
        indexes = {
                @Index(
                        name = "idx_community_identification_observation_created",
                        columnList = "observation_id, created_at, id"
                ),
                @Index(
                        name = "idx_community_identification_user_created",
                        columnList = "user_id, created_at, id"
                )
        },
        uniqueConstraints = @UniqueConstraint(
                name = "uk_community_identification_observation_user",
                columnNames = {"observation_id", "user_id"}
        )
)
public class CommunityIdentificationOpinion {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "observation_id", nullable = false)
    private Observation observation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "taxon_id", nullable = false)
    private long taxonId;

    @Column(name = "korean_name", length = 255)
    private String koreanName;

    @Column(name = "english_name", length = 255)
    private String englishName;

    @Column(name = "scientific_name", nullable = false, length = 255)
    private String scientificName;

    @Column(length = 500)
    private String description;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "moderation_hidden_at")
    private Instant moderationHiddenAt;

    protected CommunityIdentificationOpinion() {
    }

    public static CommunityIdentificationOpinion create(
            Observation observation,
            User user,
            TaxonResponse taxon,
            String description
    ) {
        CommunityIdentificationOpinion opinion = new CommunityIdentificationOpinion();
        opinion.id = UUID.randomUUID();
        opinion.observation = observation;
        opinion.user = user;
        opinion.update(taxon, description);
        return opinion;
    }

    public void update(TaxonResponse taxon, String description) {
        taxonId = taxon.taxonId();
        koreanName = taxon.koreanName();
        englishName = taxon.englishName();
        scientificName = taxon.scientificName();
        this.description = normalizeDescription(description);
    }

    public void delete() {
        if (deletedAt == null) {
            deletedAt = Instant.now();
        }
    }

    public void restoreAfterUserDeletion(TaxonResponse taxon, String description) {
        if (deletedAt == null || moderationHiddenAt != null) {
            throw new IllegalStateException("복원할 수 없는 동정 의견입니다.");
        }
        deletedAt = null;
        createdAt = Instant.now();
        update(taxon, description);
    }

    public void hideByModeration() {
        if (moderationHiddenAt == null) {
            moderationHiddenAt = Instant.now();
        }
    }

    public void restoreByModeration() {
        moderationHiddenAt = null;
    }

    private static String normalizeDescription(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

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
    public Observation getObservation() { return observation; }
    public User getUser() { return user; }
    public long getTaxonId() { return taxonId; }
    public String getKoreanName() { return koreanName; }
    public String getEnglishName() { return englishName; }
    public String getScientificName() { return scientificName; }
    public String getDescription() { return description; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public boolean isDeleted() { return deletedAt != null; }
    public boolean isModerationHidden() { return moderationHiddenAt != null; }
}
