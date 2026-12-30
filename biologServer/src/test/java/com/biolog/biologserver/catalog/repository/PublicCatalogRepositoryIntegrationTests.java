package com.biolog.biologserver.catalog.repository;

import com.biolog.biologserver.catalog.service.PublicCatalogService;
import com.biolog.biologserver.observation.dto.UpdateObservationRequest;
import com.biolog.biologserver.observation.service.ObservationService;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
class PublicCatalogRepositoryIntegrationTests {
    @Autowired
    private PublicCatalogRepository repository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PublicCatalogService catalogService;

    @Autowired
    private ObservationService observationService;

    @AfterEach
    void cleanUp() {
        catalogService.invalidateCache();
        jdbcTemplate.update("delete from observation_candidates");
        jdbcTemplate.update("delete from observation_photos");
        jdbcTemplate.update("delete from observations");
        userRepository.deleteAll();
    }

    @Test
    void removesCachedSpeciesImmediatelyAfterPrivateTransitionAndDeletion() {
        User owner = createUser("catalog-visibility@example.com", "catalog-visibility");
        UUID observationId = insertObservation(owner.getId(), "단풍나무", null,
                "Acer palmatum", Instant.parse("2026-08-01T01:00:00Z"), false);
        catalogService.invalidateCache();
        assertEquals(1, catalogService.findCatalog(20, null, null).entries().size());

        observationService.update(owner, observationId, new UpdateObservationRequest(true));
        assertEquals(0, catalogService.findCatalog(20, null, null).entries().size());

        observationService.update(owner, observationId, new UpdateObservationRequest(false));
        assertEquals(1, catalogService.findCatalog(20, null, null).entries().size());

        observationService.delete(owner, observationId);
        assertEquals(0, catalogService.findCatalog(20, null, null).entries().size());
    }

    @Test
    void groupsPublicObservationsAcrossUsersAndUsesLatestPublicPhoto() {
        User firstUser = createUser("catalog-one@example.com", "catalog-one");
        User secondUser = createUser("catalog-two@example.com", "catalog-two");
        Instant oldest = Instant.parse("2026-08-01T01:00:00Z");
        Instant latestPublic = Instant.parse("2026-08-03T01:00:00Z");

        UUID oldestId = insertObservation(
                firstUser.getId(),
                "민들레",
                "Common dandelion",
                " Taraxacum officinale ",
                oldest,
                false
        );
        insertPhoto(oldestId, "old-dandelion.jpg");
        UUID latestPublicId = insertObservation(
                secondUser.getId(),
                "민들레",
                "Common dandelion",
                "taraxacum OFFICINALE",
                latestPublic,
                false
        );
        insertPhoto(latestPublicId, "latest-dandelion.jpg");
        UUID privateId = insertObservation(
                firstUser.getId(),
                "민들레",
                "Common dandelion",
                "Taraxacum officinale",
                Instant.parse("2026-08-04T01:00:00Z"),
                true
        );
        insertPhoto(privateId, "private-dandelion.jpg");
        UUID deletedId = insertObservation(
                firstUser.getId(),
                "민들레",
                "Common dandelion",
                "Taraxacum officinale",
                Instant.parse("2026-08-05T01:00:00Z"),
                false
        );
        markDeleted(deletedId);

        List<PublicCatalogSpeciesRow> entries = repository.findAllSpecies();

        assertEquals(1, entries.size());
        PublicCatalogSpeciesRow entry = entries.getFirst();
        assertEquals("민들레", entry.speciesName());
        assertEquals("taraxacum OFFICINALE", entry.scientificName());
        assertEquals("taraxacum officinale", entry.normalizedScientificName());
        assertEquals(2L, entry.observationCount());
        assertEquals("latest-dandelion.jpg", entry.representativePhotoKey());
    }

    @Test
    void loadsAllNameGroupsWithoutDatabaseSortingOrPaging() {
        User user = createUser("catalog-sort@example.com", "catalog-sort");
        Instant capturedAt = Instant.parse("2026-08-01T01:00:00Z");
        insertObservation(user.getId(), "개나리", "Korean forsythia", "Forsythia koreana", capturedAt, false);
        insertObservation(user.getId(), "동백나무", "Camellia", "Camellia japonica", capturedAt, false);
        insertObservation(user.getId(), "민들레", "Dandelion", "Taraxacum officinale", capturedAt, false);
        insertObservation(user.getId(), "제비꽃", "Violet", "Viola mandshurica", capturedAt, false);
        insertObservation(user.getId(), "진달래", "Korean rhododendron", "Rhododendron mucronulatum", capturedAt, false);
        insertObservation(user.getId(), null, "Zulu", "Zingiber officinale", capturedAt, false);
        insertObservation(user.getId(), null, null, "Abelia alba", capturedAt, false);

        assertEquals(
                Set.of("개나리", "동백나무", "민들레", "제비꽃", "진달래", "Zulu", "Abelia alba"),
                repository.findAllSpecies().stream()
                        .map(PublicCatalogSpeciesRow::speciesName)
                        .collect(java.util.stream.Collectors.toSet())
        );
    }

    @Test
    void returnsOnlyPublicSpeciesObservationsInNewestFirstOrder() {
        User user = createUser("catalog-detail@example.com", "catalog-detail");
        String scientificName = "Viola mandshurica";
        UUID newestId = UUID.fromString("00000000-0000-0000-0000-000000000003");
        UUID sameTimeOlderId = UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID oldestId = UUID.fromString("00000000-0000-0000-0000-000000000001");
        Instant newestTime = Instant.parse("2026-08-03T01:00:00Z");
        insertObservation(newestId, user.getId(), "제비꽃", null, scientificName, newestTime, false);
        insertObservation(
                sameTimeOlderId,
                user.getId(),
                "제비꽃",
                null,
                scientificName,
                newestTime,
                false
        );
        insertObservation(
                oldestId,
                user.getId(),
                "제비꽃",
                null,
                scientificName,
                Instant.parse("2026-08-01T01:00:00Z"),
                false
        );
        insertObservation(
                user.getId(),
                "제비꽃",
                null,
                scientificName,
                Instant.parse("2026-08-04T01:00:00Z"),
                true
        );

        List<PublicCatalogObservationRow> firstPage = repository.findSpeciesObservations(
                scientificName.toLowerCase(),
                null,
                null,
                2
        );
        List<PublicCatalogObservationRow> secondPage = repository.findSpeciesObservations(
                scientificName.toLowerCase(),
                newestTime,
                sameTimeOlderId,
                2
        );

        assertEquals(
                List.of(newestId, sameTimeOlderId),
                firstPage.stream().map(PublicCatalogObservationRow::observationId).toList()
        );
        assertEquals(
                List.of(oldestId),
                secondPage.stream().map(PublicCatalogObservationRow::observationId).toList()
        );
        assertEquals(
                List.of(scientificName.toLowerCase()),
                repository.findAllSpecies().stream()
                        .map(PublicCatalogSpeciesRow::normalizedScientificName)
                        .toList()
        );
    }

    private User createUser(String email, String nickname) {
        return userRepository.saveAndFlush(User.emailUser(email, "hashed-password", nickname));
    }

    private UUID insertObservation(
            Integer userId,
            String koreanName,
            String englishName,
            String scientificName,
            Instant capturedAt,
            boolean invisible
    ) {
        return insertObservation(
                UUID.randomUUID(),
                userId,
                koreanName,
                englishName,
                scientificName,
                capturedAt,
                invisible
        );
    }

    private UUID insertObservation(
            UUID observationId,
            Integer userId,
            String koreanName,
            String englishName,
            String scientificName,
            Instant capturedAt,
            boolean invisible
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
                    selected_english_name,
                    latitude,
                    longitude,
                    accuracy_meters,
                    captured_at,
                    location_measured_at,
                    created_at,
                    updated_at,
                    is_invisible
                ) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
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
                englishName,
                37.5,
                127.0,
                5.0,
                Timestamp.from(capturedAt),
                Timestamp.from(capturedAt),
                Timestamp.from(capturedAt),
                Timestamp.from(capturedAt),
                invisible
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

    private void markDeleted(UUID observationId) {
        jdbcTemplate.update(
                "update observations set deleted_at = ? where id = ?",
                Timestamp.from(Instant.parse("2026-08-06T01:00:00Z")),
                observationId
        );
    }

}
