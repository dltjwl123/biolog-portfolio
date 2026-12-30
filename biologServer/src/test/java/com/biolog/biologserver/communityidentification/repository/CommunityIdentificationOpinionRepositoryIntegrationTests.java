package com.biolog.biologserver.communityidentification.repository;

import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;
import com.biolog.biologserver.challenge.dto.ChallengeUpdates;
import com.biolog.biologserver.challenge.service.ChallengeService;
import com.biolog.biologserver.communityidentification.dto.SaveCommunityIdentificationOpinionRequest;
import com.biolog.biologserver.communityidentification.service.CommunityIdentificationService;
import com.biolog.biologserver.notification.service.NotificationService;
import com.biolog.biologserver.taxonomy.dto.TaxonResponse;
import com.biolog.biologserver.taxonomy.service.TaxonService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@SpringBootTest
class CommunityIdentificationOpinionRepositoryIntegrationTests {
    @Autowired
    private CommunityIdentificationOpinionRepository opinionRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CommunityIdentificationService opinionService;

    @Autowired
    private NotificationService notificationService;

    @MockitoBean
    private TaxonService taxonService;

    @MockitoBean
    private ChallengeService challengeService;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from notifications");
        jdbcTemplate.update("delete from community_identification_opinions");
        jdbcTemplate.update("delete from observation_photos");
        jdbcTemplate.update("delete from observations");
        userRepository.deleteAll();
    }

    @Test
    void physicallyDeletesOpinionAndKeepsOldNotificationWhileRecreationGetsNewId() {
        User observer = userRepository.saveAndFlush(
                User.emailUser("recreate-observer@example.com", "hashed-password", "recreate-observer")
        );
        User identifier = userRepository.saveAndFlush(
                User.emailUser("recreate-identifier@example.com", "hashed-password", "recreate-identifier")
        );
        UUID observationId = insertObservation(observer.getId(), false, null, Instant.now());
        when(taxonService.requireActiveSpecies(1)).thenReturn(
                new TaxonResponse(1, "단풍나무", null, "Acer palmatum", "단풍나무")
        );
        when(taxonService.requireActiveSpecies(2)).thenReturn(
                new TaxonResponse(2, "은행나무", null, "Ginkgo biloba", "은행나무")
        );
        when(challengeService.process(any())).thenReturn(ChallengeUpdates.empty());

        var first = opinionService.create(observationId, identifier,
                new SaveCommunityIdentificationOpinionRequest(1, "첫 의견")).result();
        var notification = notificationService.findAll(observer.getId(), null).notifications().getFirst();
        notificationService.markRead(notification.notificationId(), observer.getId());

        for (int attempt = 0; attempt < 2; attempt++) {
            opinionService.delete(observationId, first.opinionId(), identifier);
            assertFalse(opinionRepository.existsByObservationIdAndUserId(observationId, identifier.getId()));
            var recreated = opinionService.create(observationId, identifier,
                    new SaveCommunityIdentificationOpinionRequest(2, "다시 작성한 의견")).result();
            assertFalse(first.opinionId().equals(recreated.opinionId()));
            assertFalse(opinionRepository.existsById(first.opinionId()));
            var persisted = opinionRepository.findByObservationIdAndUserId(observationId, identifier.getId())
                    .orElseThrow();
            assertEquals(2, persisted.getTaxonId());
            assertEquals("다시 작성한 의견", persisted.getDescription());
            assertTrue(persisted.getCreatedAt().isAfter(first.createdAt()));
            assertTrue(Duration.between(recreated.createdAt(), persisted.getCreatedAt())
                    .abs().toNanos() <= 1_000);
            assertFalse(persisted.isDeleted());
            first = recreated;
        }

        var notifications = notificationService.findAll(observer.getId(), null);
        assertEquals(3, notifications.notifications().size());
        var oldNotification = notifications.notifications().stream()
                .filter(item -> item.notificationId().equals(notification.notificationId())).findFirst().orElseThrow();
        assertTrue(oldNotification.opinionDeleted());
        org.junit.jupiter.api.Assertions.assertNull(oldNotification.opinionId());
        assertEquals(2, notifications.unreadCount());
    }

    @Test
    void includesObservationAvailabilityAndHidesUnavailablePhotos() {
        User observer = userRepository.saveAndFlush(
                User.emailUser("observer-status@example.com", "hashed-password", "status-observer")
        );
        User identifier = userRepository.saveAndFlush(
                User.emailUser("identifier-status@example.com", "hashed-password", "status-identifier")
        );
        Instant baseTime = Instant.parse("2026-09-04T01:00:00Z");
        UUID publicObservationId = insertObservation(
                observer.getId(),
                false,
                null,
                baseTime
        );
        UUID invisibleObservationId = insertObservation(
                observer.getId(),
                true,
                null,
                baseTime.plusSeconds(1)
        );
        UUID deletedObservationId = insertObservation(
                observer.getId(),
                false,
                baseTime.plusSeconds(2),
                baseTime.plusSeconds(2)
        );
        insertPhoto(publicObservationId, "public.jpg");
        insertPhoto(invisibleObservationId, "invisible.jpg");
        insertPhoto(deletedObservationId, "deleted.jpg");
        insertOpinion(publicObservationId, identifier.getId(), baseTime);
        insertOpinion(invisibleObservationId, identifier.getId(), baseTime.plusSeconds(1));
        insertOpinion(deletedObservationId, identifier.getId(), baseTime.plusSeconds(2));

        List<MyIdentificationOpinionProjection> opinions = opinionRepository.findMinePage(
                identifier.getId(),
                identifier.getId(),
                false,
                null,
                null,
                PageRequest.of(0, 20)
        );

        assertEquals(3, opinions.size());
        MyIdentificationOpinionProjection deleted = opinions.get(0);
        assertFalse(deleted.getObservationInvisible());
        assertTrue(deleted.getObservationDeleted());
        assertNull(deleted.getObservationPhotoKey());

        MyIdentificationOpinionProjection invisible = opinions.get(1);
        assertTrue(invisible.getObservationInvisible());
        assertFalse(invisible.getObservationDeleted());
        assertNull(invisible.getObservationPhotoKey());

        MyIdentificationOpinionProjection visible = opinions.get(2);
        assertFalse(visible.getObservationInvisible());
        assertFalse(visible.getObservationDeleted());
        assertEquals("public.jpg", visible.getObservationPhotoKey());
    }

    private UUID insertObservation(
            Integer userId,
            boolean isInvisible,
            Instant deletedAt,
            Instant capturedAt
    ) {
        UUID observationId = UUID.randomUUID();
        jdbcTemplate.update(
                """
                insert into observations (
                    id,
                    user_id,
                    idempotency_key,
                    identification_id,
                    selected_candidate_index,
                    identification_provider,
                    selected_scientific_name,
                    selected_scientific_name_without_author,
                    selected_korean_name,
                    latitude,
                    longitude,
                    accuracy_meters,
                    captured_at,
                    location_measured_at,
                    created_at,
                    updated_at,
                    deleted_at,
                    is_invisible
                ) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                observationId,
                userId,
                observationId.toString(),
                UUID.randomUUID(),
                0,
                "PLANTNET",
                "Taraxacum officinale",
                "Taraxacum officinale",
                "민들레",
                37.5,
                127.0,
                5.0,
                Timestamp.from(capturedAt),
                Timestamp.from(capturedAt),
                Timestamp.from(capturedAt),
                Timestamp.from(capturedAt),
                deletedAt == null ? null : Timestamp.from(deletedAt),
                isInvisible
        );
        return observationId;
    }

    private void insertPhoto(UUID observationId, String objectKey) {
        jdbcTemplate.update(
                """
                insert into observation_photos (
                    observation_id,
                    image_index,
                    s3_object_key,
                    organ,
                    width,
                    height,
                    original_size,
                    optimized_size,
                    content_type
                ) values (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                observationId,
                0,
                objectKey,
                "AUTO",
                800,
                1200,
                1_000,
                700,
                "image/jpeg"
        );
    }

    private void insertOpinion(UUID observationId, Integer userId, Instant createdAt) {
        jdbcTemplate.update(
                """
                insert into community_identification_opinions (
                    id,
                    observation_id,
                    user_id,
                    taxon_id,
                    korean_name,
                    scientific_name,
                    description,
                    created_at,
                    updated_at
                ) values (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                UUID.randomUUID(),
                observationId,
                userId,
                1L,
                "민들레",
                "Taraxacum officinale",
                "동정 의견",
                Timestamp.from(createdAt),
                Timestamp.from(createdAt)
        );
    }
}
