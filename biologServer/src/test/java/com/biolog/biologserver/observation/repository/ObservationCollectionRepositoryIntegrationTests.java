package com.biolog.biologserver.observation.repository;

import com.biolog.biologserver.observation.domain.Observation;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.ByteBuffer;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class ObservationCollectionRepositoryIntegrationTests {
    @Autowired
    private ObservationRepository observationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from observation_candidates");
        jdbcTemplate.update("delete from observation_photos");
        jdbcTemplate.update("delete from observations");
        userRepository.deleteAll();
    }

    @Test
    void groupsOnlyCurrentUsersSpeciesAndUsesLatestObservationPhoto() {
        User currentUser = userRepository.saveAndFlush(
                User.emailUser("collector@example.com", "hashed-password", "collector")
        );
        User otherUser = userRepository.saveAndFlush(
                User.emailUser("other@example.com", "hashed-password", "other-user")
        );
        Instant firstDandelion = Instant.parse("2026-08-01T01:00:00Z");
        Instant violetObservedAt = Instant.parse("2026-08-10T01:00:00Z");
        Instant latestDandelion = Instant.parse("2026-08-20T01:00:00Z");

        UUID oldDandelionId = insertObservation(
                currentUser.getId(),
                "민들레",
                "Taraxacum officinale",
                firstDandelion
        );
        insertPhoto(oldDandelionId, "old-dandelion.jpg");
        UUID violetId = insertObservation(
                currentUser.getId(),
                "제비꽃",
                "Viola mandshurica",
                violetObservedAt
        );
        insertPhoto(violetId, "violet.jpg");
        UUID latestDandelionId = insertObservation(
                currentUser.getId(),
                "민들레",
                "Taraxacum officinale",
                latestDandelion
        );
        insertPhoto(latestDandelionId, "latest-dandelion.jpg");
        insertObservation(
                otherUser.getId(),
                "민들레",
                "Taraxacum officinale",
                Instant.parse("2026-08-21T01:00:00Z")
        );

        List<ObservationCollectionEntryProjection> entries =
                observationRepository.findCollectionEntries(
                        currentUser.getId(),
                        currentUser.getId(),
                        false,
                        null,
                        null,
                        PageRequest.of(0, 20)
                );

        assertEquals(2, entries.size());
        ObservationCollectionEntryProjection dandelion = entries.getFirst();
        assertEquals("민들레", dandelion.getSpeciesName());
        assertEquals("Taraxacum officinale", dandelion.getScientificName());
        assertEquals(2L, dandelion.getObservationCount());
        assertEquals(firstDandelion, projectionInstant(dandelion.getFirstObservedAt()));
        assertEquals(latestDandelion, projectionInstant(dandelion.getLastObservedAt()));
        assertEquals("latest-dandelion.jpg", dandelion.getRepresentativePhotoKey());
        assertEquals("Viola mandshurica", entries.get(1).getScientificName());
    }

    @Test
    void pagesCollectionSpeciesWithoutDuplicatesAtEqualTimestamps() {
        User user = userRepository.saveAndFlush(
                User.emailUser("collection-pager@example.com", "hashed-password", "pager")
        );
        Instant latestObservedAt = Instant.parse("2026-08-20T01:00:00Z");
        Instant olderObservedAt = Instant.parse("2026-08-19T01:00:00Z");
        insertObservation(user.getId(), "가", "Alpha plant", latestObservedAt);
        insertObservation(user.getId(), "나", "Beta plant", latestObservedAt);
        insertObservation(user.getId(), "다", "Gamma plant", latestObservedAt);
        insertObservation(user.getId(), "라", "Delta older plant", olderObservedAt);

        List<ObservationCollectionEntryProjection> firstPage = observationRepository
                .findCollectionEntries(
                        user.getId(),
                        user.getId(),
                        false,
                        null,
                        null,
                        PageRequest.of(0, 2)
                );
        List<ObservationCollectionEntryProjection> secondPage = observationRepository
                .findCollectionEntries(
                        user.getId(),
                        user.getId(),
                        true,
                        latestObservedAt,
                        "Beta plant",
                        PageRequest.of(0, 2)
                );

        assertEquals(
                List.of("Alpha plant", "Beta plant"),
                firstPage.stream()
                        .map(ObservationCollectionEntryProjection::getScientificName)
                        .toList()
        );
        assertEquals(
                List.of("Gamma plant", "Delta older plant"),
                secondPage.stream()
                        .map(ObservationCollectionEntryProjection::getScientificName)
                        .toList()
        );
    }

    @Test
    void pagesOneUsersSpeciesWithTimestampAndUuidTieBreaker() {
        User currentUser = userRepository.saveAndFlush(
                User.emailUser("pager@example.com", "hashed-password", "pager")
        );
        User otherUser = userRepository.saveAndFlush(
                User.emailUser("other-pager@example.com", "hashed-password", "other-pager")
        );
        String scientificName = "Taraxacum officinale";
        Instant latestObservedAt = Instant.parse("2026-08-20T01:00:00Z");
        Instant olderObservedAt = Instant.parse("2026-08-01T01:00:00Z");
        UUID latestId = UUID.fromString("00000000-0000-0000-0000-000000000003");
        UUID secondId = UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID thirdId = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID olderId = UUID.fromString("00000000-0000-0000-0000-000000000004");
        insertObservation(
                latestId,
                currentUser.getId(),
                "민들레",
                scientificName,
                latestObservedAt
        );
        insertObservation(
                secondId,
                currentUser.getId(),
                "민들레",
                scientificName,
                latestObservedAt
        );
        insertPhoto(secondId, "second.jpg");
        insertObservation(
                thirdId,
                currentUser.getId(),
                "민들레",
                scientificName,
                latestObservedAt
        );
        insertPhoto(thirdId, "third.jpg");
        insertObservation(
                olderId,
                currentUser.getId(),
                "민들레",
                scientificName,
                olderObservedAt
        );
        insertPhoto(olderId, "older.jpg");
        insertObservation(
                otherUser.getId(),
                "민들레",
                scientificName,
                latestObservedAt.plusSeconds(1)
        );
        insertObservation(
                currentUser.getId(),
                "제비꽃",
                "Viola mandshurica",
                latestObservedAt.plusSeconds(2)
        );

        ObservationCollectionEntryProjection summary = observationRepository
                .findCollectionSpeciesEntry(
                        currentUser.getId(),
                        currentUser.getId(),
                        scientificName
                )
                .orElseThrow();
        List<ObservationCollectionObservationProjection> firstPage =
                observationRepository.findCollectionSpeciesObservations(
                        currentUser.getId(),
                        currentUser.getId(),
                        scientificName,
                        false,
                        null,
                        null,
                        3
                );
        List<ObservationCollectionObservationProjection> secondPage =
                observationRepository.findCollectionSpeciesObservations(
                        currentUser.getId(),
                        currentUser.getId(),
                        scientificName,
                        true,
                        latestObservedAt,
                        thirdId.toString(),
                        3
                );

        assertEquals(4L, summary.getObservationCount());
        assertEquals(
                olderObservedAt,
                projectionInstant(summary.getFirstObservedAt())
        );
        assertEquals(
                latestObservedAt,
                projectionInstant(summary.getLastObservedAt())
        );
        assertNull(summary.getRepresentativePhotoKey());
        assertEquals(List.of(latestId, secondId, thirdId), firstPage.stream()
                .map(ObservationCollectionRepositoryIntegrationTests::projectionUuid)
                .toList());
        assertNull(firstPage.getFirst().getPhotoKey());
        assertEquals("second.jpg", firstPage.get(1).getPhotoKey());
        assertEquals(List.of(olderId), secondPage.stream()
                .map(ObservationCollectionRepositoryIntegrationTests::projectionUuid)
                .toList());
        assertEquals(
                Optional.empty(),
                observationRepository.findCollectionSpeciesEntry(
                        otherUser.getId(),
                        otherUser.getId(),
                        "Viola mandshurica"
                )
        );
    }

    @Test
    void returnsOnlyRecentPublicObservationsWithStableOrderAndFirstPhoto() {
        User user = userRepository.saveAndFlush(
                User.emailUser("recent@example.com", "hashed-password", "recent-observer")
        );
        Instant sameCapturedAt = Instant.parse("2026-09-10T01:00:00Z");
        UUID firstId = UUID.fromString("00000000-0000-0000-0000-000000000003");
        UUID secondId = UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID olderId = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID invisibleId = UUID.fromString("00000000-0000-0000-0000-000000000004");
        UUID deletedId = UUID.fromString("00000000-0000-0000-0000-000000000005");
        insertObservation(firstId, user.getId(), "개나리", "Forsythia koreana", sameCapturedAt);
        insertPhoto(firstId, "recent-first.jpg");
        insertObservation(secondId, user.getId(), "민들레", "Taraxacum officinale", sameCapturedAt);
        insertObservation(
                olderId,
                user.getId(),
                "제비꽃",
                "Viola mandshurica",
                sameCapturedAt.minusSeconds(1)
        );
        insertObservation(
                invisibleId,
                user.getId(),
                "비공개 식물",
                "Private plant",
                sameCapturedAt.plusSeconds(2)
        );
        insertObservation(
                deletedId,
                user.getId(),
                "삭제 식물",
                "Deleted plant",
                sameCapturedAt.plusSeconds(1)
        );
        jdbcTemplate.update(
                "update observations set is_invisible = true where id = ?",
                invisibleId
        );
        jdbcTemplate.update(
                "update observations set deleted_at = ? where id = ?",
                Timestamp.from(sameCapturedAt.plusSeconds(3)),
                deletedId
        );

        List<RecentObservationProjection> recent =
                observationRepository.findRecentPublicObservations(PageRequest.of(0, 2));

        assertEquals(List.of(firstId, secondId), recent.stream()
                .map(ObservationCollectionRepositoryIntegrationTests::recentProjectionUuid)
                .toList());
        assertEquals("recent-first.jpg", recent.getFirst().getPhotoKey());
        assertEquals("recent-observer", recent.getFirst().getObserverNickname());
    }

    @Test
    void searchesMapByKoreanEnglishAndScientificNames() {
        User user = userRepository.saveAndFlush(
                User.emailUser("map-search@example.com", "hashed-password", "map-searcher")
        );
        UUID observationId = insertObservation(
                user.getId(),
                "단풍나무",
                "Acer palmatum",
                Instant.parse("2026-08-20T01:00:00Z")
        );
        jdbcTemplate.update(
                "update observations set selected_english_name = ? where id = ?",
                "Japanese maple",
                observationId
        );

        assertEquals(1, findMapPoints("%단풍%").size());
        assertEquals(1, findMapPoints("%japanese%").size());
        assertEquals(1, findMapPoints("%palmatum%").size());
        ObservationMapPointProjection result = findMapPoints("%maple%").getFirst();
        assertEquals("단풍나무", result.koreanName());
        assertEquals("Japanese maple", result.englishName());
    }

    @Test
    void collectionFallsBackToStoredEnglishName() {
        User user = userRepository.saveAndFlush(
                User.emailUser("english@example.com", "hashed-password", "english-user")
        );
        UUID observationId = insertObservation(
                user.getId(),
                null,
                "Acer palmatum",
                Instant.parse("2026-08-20T01:00:00Z")
        );
        jdbcTemplate.update(
                "update observations set selected_english_name = ? where id = ?",
                "Japanese maple",
                observationId
        );

        ObservationCollectionEntryProjection entry = observationRepository
                .findCollectionEntries(
                        user.getId(), user.getId(), false, null, null, PageRequest.of(0, 20)
                )
                .getFirst();

        assertEquals("Japanese maple", entry.getSpeciesName());
        assertEquals("Japanese maple", entry.getEnglishName());
        assertNull(entry.getKoreanName());
    }

    @Test
    void hidesInvisibleObservationsFromGuestsAndOtherUsersButNotOwner() {
        User owner = userRepository.saveAndFlush(
                User.emailUser("private-owner@example.com", "hashed-password", "private-owner")
        );
        User viewer = userRepository.saveAndFlush(
                User.emailUser("private-viewer@example.com", "hashed-password", "private-viewer")
        );
        String scientificName = "Taraxacum officinale";
        UUID publicId = insertObservation(
                owner.getId(),
                "민들레",
                scientificName,
                Instant.parse("2026-08-20T01:00:00Z")
        );
        UUID invisibleId = insertObservation(
                owner.getId(),
                "민들레",
                scientificName,
                Instant.parse("2026-08-21T01:00:00Z")
        );
        jdbcTemplate.update(
                "update observations set is_invisible = true where id = ?",
                invisibleId
        );

        assertFalse(jdbcTemplate.queryForObject(
                "select is_invisible from observations where id = ?",
                Boolean.class,
                publicId
        ));
        assertNull(jdbcTemplate.queryForObject(
                "select deleted_at from observations where id = ?",
                Timestamp.class,
                publicId
        ));
        assertEquals(1, observationRepository.findMapPoints(
                null, 37.0, 126.0, 38.0, 128.0, null
        ).size());
        assertEquals(2, observationRepository.findMapPoints(
                owner.getId(), 37.0, 126.0, 38.0, 128.0, null
        ).size());
        assertEquals(1L, observationRepository.findCollectionEntries(
                owner.getId(), viewer.getId(), false, null, null, PageRequest.of(0, 20)
        ).getFirst().getObservationCount());
        assertEquals(0L, observationRepository.findCollectionEntries(
                owner.getId(), viewer.getId(), false, null, null, PageRequest.of(0, 20)
        ).getFirst().getInvisibleObservationCount());
        ObservationCollectionEntryProjection ownerEntry = observationRepository
                .findCollectionEntries(
                owner.getId(), owner.getId(), false, null, null, PageRequest.of(0, 20)
        ).getFirst();
        assertEquals(2L, ownerEntry.getObservationCount());
        assertEquals(1L, ownerEntry.getInvisibleObservationCount());
        assertEquals(1, observationRepository.findCollectionSpeciesObservations(
                owner.getId(), viewer.getId(), scientificName, false, null, null, 20
        ).size());
        List<ObservationCollectionObservationProjection> ownerObservations =
                observationRepository.findCollectionSpeciesObservations(
                owner.getId(), owner.getId(), scientificName, false, null, null, 20
        );
        assertEquals(2, ownerObservations.size());
        assertEquals(invisibleId, projectionUuid(ownerObservations.getFirst()));
        assertTrue(ownerObservations.getFirst().getIsInvisible());
        assertFalse(ownerObservations.get(1).getIsInvisible());
        ObservationCollectionTotalsProjection ownerTotals = observationRepository
                .findCollectionTotals(owner.getId(), owner.getId());
        assertEquals(1L, ownerTotals.getSpeciesCount());
        assertEquals(2L, ownerTotals.getObservationCount());
        assertEquals(1L, ownerTotals.getInvisibleObservationCount());
        ObservationCollectionTotalsProjection viewerTotals = observationRepository
                .findCollectionTotals(owner.getId(), viewer.getId());
        assertEquals(1L, viewerTotals.getObservationCount());
        assertEquals(0L, viewerTotals.getInvisibleObservationCount());
        List<ObservationCollectionEntryProjection> preview = observationRepository
                .findCollectionEntries(
                        owner.getId(),
                        owner.getId(),
                        false,
                        null,
                        null,
                        PageRequest.of(0, 3)
                );
        assertEquals(1, preview.size());
        assertEquals(1L, preview.getFirst().getInvisibleObservationCount());
    }

    @Test
    void searchesAndClustersObscuredObservationsByViewerVisibleLocation() {
        User owner = userRepository.saveAndFlush(
                User.emailUser("obscured-map@example.com", "hashed-password", "obscured-map")
        );
        UUID observationId = insertObservation(
                owner.getId(),
                "민들레",
                "Taraxacum officinale",
                Instant.parse("2026-08-20T01:00:00Z")
        );
        jdbcTemplate.update(
                """
                update observations
                set is_obscured = true,
                    obscured_latitude = 37.7,
                    obscured_longitude = 127.2
                where id = ?
                """,
                observationId
        );

        List<ObservationMapPointProjection> guestPoints = observationRepository.findMapPoints(
                null, 37.6, 127.1, 37.8, 127.3, null
        );
        assertEquals(1, guestPoints.size());
        assertEquals(37.7, guestPoints.getFirst().latitude());
        assertEquals(127.2, guestPoints.getFirst().longitude());
        assertTrue(guestPoints.getFirst().isObscured());
        assertTrue(observationRepository.findMapPoints(
                null, 37.4, 126.9, 37.6, 127.1, null
        ).isEmpty());
        assertTrue(observationRepository.findMapPoints(
                owner.getId(), 37.6, 127.1, 37.8, 127.3, null
        ).isEmpty());
        List<ObservationMapPointProjection> ownerPoints = observationRepository.findMapPoints(
                owner.getId(), 37.4, 126.9, 37.6, 127.1, null
        );
        assertEquals(1, ownerPoints.size());
        assertEquals(37.5, ownerPoints.getFirst().latitude());
        assertEquals(127.0, ownerPoints.getFirst().longitude());

        List<ObservationMapClusterProjection> guestClusters =
                observationRepository.findMapClusters(
                        null, 37.6, 127.1, 37.8, 127.3, 67_108_864.0, 64.0, null
                );
        assertEquals(1L, guestClusters.stream()
                .mapToLong(ObservationMapClusterProjection::getObservationCount)
                .sum());
        assertEquals(1, guestClusters.getFirst().getObscured());
        List<ObservationMapClusterProjection> ownerClusters =
                observationRepository.findMapClusters(
                        owner.getId(),
                        37.4,
                        126.9,
                        37.6,
                        127.1,
                        67_108_864.0,
                        64.0,
                        null
                );
        assertEquals(1, ownerClusters.size());
        assertEquals(37.5, ownerClusters.getFirst().getLatitude());
        assertEquals(127.0, ownerClusters.getFirst().getLongitude());
    }

    @Test
    void excludesDeletedObservationsFromMapClustersAndCollection() {
        User owner = userRepository.saveAndFlush(
                User.emailUser("deleted-owner@example.com", "hashed-password", "deleted-owner")
        );
        String scientificName = "Taraxacum officinale";
        insertObservation(
                owner.getId(),
                "민들레",
                scientificName,
                Instant.parse("2026-08-20T01:00:00Z")
        );
        UUID deletedId = insertObservation(
                owner.getId(),
                "민들레",
                scientificName,
                Instant.parse("2026-08-21T01:00:00Z")
        );
        jdbcTemplate.update(
                "update observations set deleted_at = ? where id = ?",
                Timestamp.from(Instant.parse("2026-08-22T01:00:00Z")),
                deletedId
        );

        assertEquals(1, observationRepository.findMapPoints(
                owner.getId(), 37.0, 126.0, 38.0, 128.0, null
        ).size());
        long clusterObservationCount = observationRepository.findMapClusters(
                        owner.getId(),
                        37.0,
                        126.0,
                        38.0,
                        128.0,
                        67_108_864.0,
                        64.0,
                        null
                ).stream()
                .mapToLong(ObservationMapClusterProjection::getObservationCount)
                .sum();
        assertEquals(1L, clusterObservationCount);
        assertEquals(1L, observationRepository.findCollectionEntries(
                owner.getId(), owner.getId(), false, null, null, PageRequest.of(0, 20)
        ).getFirst().getObservationCount());
        assertEquals(1L, observationRepository.findCollectionSpeciesEntry(
                owner.getId(), owner.getId(), scientificName
        ).orElseThrow().getObservationCount());
        assertEquals(1, observationRepository.findCollectionSpeciesObservations(
                owner.getId(), owner.getId(), scientificName, false, null, null, 20
        ).size());
    }

    private List<ObservationMapPointProjection> findMapPoints(String queryPattern) {
        return observationRepository.findMapPoints(
                null,
                37.0,
                126.0,
                38.0,
                128.0,
                queryPattern
        );
    }

    private static UUID projectionUuid(
            ObservationCollectionObservationProjection projection
    ) {
        Object value = projection.getObservationId();
        if (value instanceof UUID uuid) {
            return uuid;
        }
        byte[] bytes = assertInstanceOf(byte[].class, value);
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        return new UUID(buffer.getLong(), buffer.getLong());
    }

    private static Instant projectionInstant(Object value) {
        if (value instanceof Instant instant) {
            return instant;
        }
        return assertInstanceOf(OffsetDateTime.class, value).toInstant();
    }

    private static UUID recentProjectionUuid(RecentObservationProjection projection) {
        Object value = projection.getObservationId();
        if (value instanceof UUID uuid) {
            return uuid;
        }
        byte[] bytes = assertInstanceOf(byte[].class, value);
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        return new UUID(buffer.getLong(), buffer.getLong());
    }

    private UUID insertObservation(
            Integer userId,
            String koreanName,
            String scientificName,
            Instant capturedAt
    ) {
        return insertObservation(
                UUID.randomUUID(),
                userId,
                koreanName,
                scientificName,
                capturedAt
        );
    }

    private UUID insertObservation(
            UUID observationId,
            Integer userId,
            String koreanName,
            String scientificName,
            Instant capturedAt
    ) {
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
                    updated_at
                ) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                observationId,
                userId,
                observationId.toString(),
                UUID.randomUUID(),
                0,
                "PLANTNET",
                scientificName,
                scientificName,
                koreanName,
                37.5,
                127.0,
                5.0,
                Timestamp.from(capturedAt),
                Timestamp.from(capturedAt),
                Timestamp.from(capturedAt),
                Timestamp.from(capturedAt)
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
}
