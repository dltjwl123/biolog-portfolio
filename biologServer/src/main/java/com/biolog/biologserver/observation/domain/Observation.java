package com.biolog.biologserver.observation.domain;

import com.biolog.biologserver.identification.domain.IdentificationProvider;
import com.biolog.biologserver.identification.dto.IdentificationResponse;
import com.biolog.biologserver.identification.dto.PendingIdentification;
import com.biolog.biologserver.user.domain.User;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(
        name = "observations",
        indexes = {
                @Index(name = "idx_observation_map_location", columnList = "latitude, longitude"),
                @Index(name = "idx_observation_captured_at", columnList = "captured_at"),
                @Index(
                        name = "idx_observation_collection_species",
                        columnList = "user_id, selected_scientific_name_without_author, captured_at, id"
                ),
                @Index(
                        name = "idx_observation_public_catalog",
                        columnList = "is_invisible, deleted_at, selected_scientific_name_without_author, captured_at, id"
                )
        },
        uniqueConstraints = @UniqueConstraint(
                name = "uk_observation_user_idempotency",
                columnNames = {"user_id", "idempotency_key"}
        )
)
public class Observation {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "idempotency_key", nullable = false, length = 64)
    private String idempotencyKey;

    @Column(name = "identification_id", nullable = false)
    private UUID identificationId;

    @Column(name = "selected_candidate_index", nullable = false)
    private int selectedCandidateIndex;

    @Enumerated(EnumType.STRING)
    @Column(name = "identification_provider", nullable = false, length = 32)
    private IdentificationProvider identificationProvider;

    @Column(name = "identification_model_version", length = 128)
    private String identificationModelVersion;

    @Column(name = "selected_scientific_name", nullable = false, length = 255)
    private String selectedScientificName;

    @Column(name = "selected_scientific_name_without_author", nullable = false, length = 255)
    private String selectedScientificNameWithoutAuthor;

    @Column(name = "selected_korean_name", length = 255)
    private String selectedKoreanName;

    @Column(name = "selected_english_name", length = 255)
    private String selectedEnglishName;

    @Column(nullable = false) private double latitude;
    @Column(nullable = false) private double longitude;
    @Column(name = "accuracy_meters", nullable = false) private double accuracyMeters;
    @Column(name = "captured_at", nullable = false) private Instant capturedAt;
    @Column(name = "location_measured_at", nullable = false) private Instant locationMeasuredAt;

    @Column(
            name = "is_user_selected_location",
            nullable = false,
            columnDefinition = "boolean default false"
    )
    private boolean isUserSelectedLocation;

    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "moderation_hidden_at")
    private Instant moderationHiddenAt;

    @Column(name = "is_invisible", nullable = false, columnDefinition = "boolean default false")
    private boolean isInvisible;

    @Column(name = "is_obscured", nullable = false, columnDefinition = "boolean default false")
    private boolean isObscured;

    @Column(name = "obscured_latitude")
    private Double obscuredLatitude;

    @Column(name = "obscured_longitude")
    private Double obscuredLongitude;

    @OneToMany(mappedBy = "observation", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("imageIndex ASC")
    private List<ObservationPhoto> photos = new ArrayList<>();

    @OneToMany(mappedBy = "observation", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ObservationCandidate> candidates = new ArrayList<>();

    protected Observation() {
    }

    public static Observation create(
            UUID id,
            User user,
            String idempotencyKey,
            PendingIdentification pending,
            int selectedCandidateIndex,
            List<String> permanentKeys,
            boolean isInvisible
    ) {
        return create(
                id, user, idempotencyKey, pending, selectedCandidateIndex, permanentKeys,
                isInvisible ? ObservationVisibility.PRIVATE : ObservationVisibility.PUBLIC,
                null
        );
    }

    public static Observation create(
            UUID id,
            User user,
            String idempotencyKey,
            PendingIdentification pending,
            int selectedCandidateIndex,
            List<String> permanentKeys,
            ObservationVisibility visibility,
            ObscuredLocationGenerator.Location obscuredLocation
    ) {
        IdentificationResponse.Candidate selected = pending.candidates().get(selectedCandidateIndex);
        Observation observation = new Observation();
        observation.id = id;
        observation.user = user;
        observation.idempotencyKey = idempotencyKey;
        observation.identificationId = pending.identificationId();
        observation.selectedCandidateIndex = selectedCandidateIndex;
        observation.identificationProvider = pending.provider();
        observation.identificationModelVersion = pending.modelVersion();
        observation.selectedScientificName = selected.scientificName();
        observation.selectedScientificNameWithoutAuthor = selected.scientificNameWithoutAuthor();
        observation.selectedKoreanName = selected.koreanName();
        observation.selectedEnglishName = selected.englishName();
        observation.latitude = pending.latitude();
        observation.longitude = pending.longitude();
        observation.accuracyMeters = pending.accuracyMeters();
        observation.capturedAt = Instant.ofEpochMilli(pending.capturedAtEpochMillis());
        observation.locationMeasuredAt = Instant.ofEpochMilli(pending.locationMeasuredAtEpochMillis());
        observation.isUserSelectedLocation = pending.requiresUserSelectedLocation();
        observation.updateVisibility(visibility, obscuredLocation);
        for (int index = 0; index < pending.photos().size(); index++) {
            observation.photos.add(ObservationPhoto.create(
                    observation, pending.photos().get(index), permanentKeys.get(index)
            ));
        }
        for (int index = 0; index < pending.candidates().size(); index++) {
            observation.candidates.add(ObservationCandidate.create(
                    observation, index, pending.candidates().get(index)
            ));
        }
        return observation;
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

    public void updateVisibility(boolean isInvisible) {
        updateVisibility(
                isInvisible ? ObservationVisibility.PRIVATE : ObservationVisibility.PUBLIC,
                null
        );
    }

    public void updateVisibility(
            ObservationVisibility visibility,
            ObscuredLocationGenerator.Location newObscuredLocation
    ) {
        if (visibility == ObservationVisibility.OBSCURED && obscuredLatitude == null) {
            if (newObscuredLocation == null) {
                throw new IllegalArgumentException("위치 흐림 좌표가 필요합니다.");
            }
            obscuredLatitude = newObscuredLocation.latitude();
            obscuredLongitude = newObscuredLocation.longitude();
        }
        isInvisible = visibility == ObservationVisibility.PRIVATE;
        isObscured = visibility == ObservationVisibility.OBSCURED;
    }

    public void delete() {
        if (deletedAt == null) {
            deletedAt = Instant.now();
        }
    }

    public void hideByModeration() {
        if (moderationHiddenAt == null) {
            moderationHiddenAt = Instant.now();
        }
    }

    public void restoreByModeration() {
        moderationHiddenAt = null;
    }

    public UUID getId() { return id; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public int getPhotoCount() { return photos.size(); }
    public String getSelectedScientificNameWithoutAuthor() { return selectedScientificNameWithoutAuthor; }
    public String getSelectedKoreanName() { return selectedKoreanName; }
    public String getSelectedEnglishName() { return selectedEnglishName; }
    public int getSelectedCandidateIndex() { return selectedCandidateIndex; }
    public IdentificationProvider getIdentificationProvider() { return identificationProvider; }
    public String getIdentificationModelVersion() { return identificationModelVersion; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }
    public Instant getCapturedAt() { return capturedAt; }
    public boolean isUserSelectedLocation() {
        return isUserSelectedLocation
                || (Double.compare(accuracyMeters, 0.0) == 0
                && capturedAt != null
                && capturedAt.equals(locationMeasuredAt));
    }
    public List<ObservationPhoto> getPhotos() { return List.copyOf(photos); }
    public User getUser() { return user; }
    public boolean isInvisible() { return isInvisible; }
    public boolean isObscured() { return isObscured; }
    public Double getObscuredLatitude() { return obscuredLatitude; }
    public Double getObscuredLongitude() { return obscuredLongitude; }
    public ObservationVisibility getVisibility() {
        if (isInvisible) {
            return ObservationVisibility.PRIVATE;
        }
        return isObscured ? ObservationVisibility.OBSCURED : ObservationVisibility.PUBLIC;
    }
    public Instant getDeletedAt() { return deletedAt; }
    public boolean isDeleted() { return deletedAt != null; }
    public boolean isModerationHidden() { return moderationHiddenAt != null; }
}
