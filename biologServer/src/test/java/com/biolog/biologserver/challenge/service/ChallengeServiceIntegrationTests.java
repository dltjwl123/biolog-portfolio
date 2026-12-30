package com.biolog.biologserver.challenge.service;

import com.biolog.biologserver.challenge.domain.CommunityIdentificationCreatedActivity;
import com.biolog.biologserver.challenge.domain.ObservationCreatedActivity;
import com.biolog.biologserver.challenge.dto.ChallengeProgressResponse;
import com.biolog.biologserver.challenge.dto.ChallengeUpdates;
import com.biolog.biologserver.challenge.dto.UnlockedChallengeResponse;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class ChallengeServiceIntegrationTests {
    private static final Instant OCCURRED_AT = Instant.parse("2026-09-01T01:00:00Z");

    @Autowired
    private ChallengeService challengeService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void calculatesMetricsFromSourceTablesAndDoesNotCreditReplayedActivities() {
        User user = createUser("도전테스트");
        User observer = createUser("관찰자테스트");
        UUID firstObservationId = insertObservation(user, "Acer palmatum", 0);

        ChallengeUpdates firstObservation = challengeService.process(
                observationActivity(firstObservationId, user, "Acer palmatum", 0)
        );
        ChallengeUpdates replayedObservation = challengeService.process(
                observationActivity(firstObservationId, user, "Acer palmatum", 0)
        );
        UUID secondObservationId = insertObservation(user, "Acer palmatum", 1);
        challengeService.process(observationActivity(
                secondObservationId,
                user,
                "Acer palmatum",
                1
        ));

        UUID targetObservationId = insertObservation(observer, "Quercus alba", 2);
        UUID opinionId = insertOpinion(user, targetObservationId, 2);
        ChallengeUpdates firstIdentification = challengeService.process(
                identificationActivity(opinionId, user, observer, targetObservationId, 2)
        );
        challengeService.process(
                identificationActivity(opinionId, user, observer, targetObservationId, 2)
        );

        ChallengeProgressResponse progress = challengeService.findProgress(user.getId());

        assertEquals(2, progress.challenges().get(2).currentCount());
        assertEquals(1, progress.challenges().get(5).currentCount());
        assertEquals(1, progress.challenges().get(8).currentCount());
        assertEquals(2, firstObservation.newlyUnlocked().size());
        assertEquals(0, replayedObservation.newlyUnlocked().size());
        assertEquals(1, firstIdentification.newlyUnlocked().size());
        assertEquals(0L, countRows("user_challenge_activity_receipts"));
    }

    @Test
    void unlocksEveryObservationThresholdWithoutStoredMetricState() {
        User user = createUser("임계값테스트");
        List<String> unlockedCodes = new ArrayList<>();

        for (int index = 0; index < 10; index++) {
            UUID observationId = insertObservation(user, "Acer palmatum", index);
            challengeService.process(observationActivity(
                            observationId,
                            user,
                            "Acer palmatum",
                            index
                    ))
                    .newlyUnlocked()
                    .stream()
                    .map(UnlockedChallengeResponse::code)
                    .forEach(unlockedCodes::add);
        }

        assertEquals(
                List.of(
                        "OBSERVATION_1",
                        "SPECIES_1",
                        "OBSERVATION_5",
                        "OBSERVATION_10"
                ),
                unlockedCodes
        );
        assertEquals(0, countMappedChallengeRows("user_metric_states"));
        assertEquals(0, countMappedChallengeRows("user_challenge_credits"));
    }

    @Test
    void ownObservationIdentificationIsExcludedByQuery() {
        User user = createUser("자기동정테스트");
        UUID observationId = insertObservation(user, "Acer palmatum", 0);
        UUID opinionId = insertOpinion(user, observationId, 0);

        ChallengeUpdates updates = challengeService.process(
                identificationActivity(opinionId, user, user, observationId, 0)
        );

        ChallengeProgressResponse progress = challengeService.findProgress(user.getId());
        assertEquals(0, updates.newlyUnlocked().size());
        assertEquals(0, progress.challenges().get(8).currentCount());
    }

    @Test
    void firstProgressQueryUnlocksChallengesFromExistingSourceData() {
        User user = createUser("소급집계테스트");
        for (int index = 0; index < 5; index++) {
            insertObservation(user, "Species " + index, index);
        }

        ChallengeProgressResponse progress = challengeService.findProgress(user.getId());

        assertEquals(4, progress.completedCount());
        assertNotNull(progress.challenges().get(0).unlockedAt());
        assertNotNull(progress.challenges().get(1).unlockedAt());
        assertNotNull(progress.challenges().get(3).unlockedAt());
        assertNotNull(progress.challenges().get(4).unlockedAt());
    }

    @Test
    void deletedSourceLowersIncompleteProgressButUnlockedBadgeRemainsComplete() {
        User user = createUser("삭제진행률테스트");
        List<UUID> opinionIds = new ArrayList<>();
        for (int index = 0; index < 5; index++) {
            User observer = createUser("삭제관찰자" + index);
            UUID observationId = insertObservation(observer, "Species " + index, index);
            UUID opinionId = insertOpinion(user, observationId, index);
            opinionIds.add(opinionId);
            challengeService.process(identificationActivity(
                    opinionId,
                    user,
                    observer,
                    observationId,
                    index
            ));
        }

        opinionIds.subList(1, opinionIds.size()).forEach(id ->
                jdbcTemplate.update(
                        "delete from community_identification_opinions where id = ?",
                        id
                )
        );
        ChallengeProgressResponse progress = challengeService.findProgress(user.getId());

        assertEquals(5, progress.challenges().get(7).currentCount());
        assertNotNull(progress.challenges().get(7).unlockedAt());
        assertEquals(1, progress.challenges().get(8).currentCount());
    }

    @Test
    void challengeTablesHaveExpectedForeignKeys() {
        List<String> foreignKeys = jdbcTemplate.queryForList(
                """
                select lower(constraint_name)
                from information_schema.table_constraints
                where constraint_type = 'FOREIGN KEY'
                """,
                String.class
        );

        assertTrue(foreignKeys.containsAll(List.of(
                "fk_user_challenge_progress_user",
                "fk_user_challenge_progress_definition",
                "fk_user_challenge_activity_receipt_user",
                "fk_user_challenge_activity_receipt_definition",
                "fk_user_achievement_user",
                "fk_user_achievement_definition",
                "fk_challenge_definition_metric",
                "fk_challenge_event_subscription_definition"
        )));
    }

    @Test
    void physicallyDeletedUserLosesObservationsProgressAndAchievements() {
        User user = createUser("물리삭제테스트");
        UUID observationId = insertObservation(user, "Acer palmatum", 0);
        challengeService.process(observationActivity(
                observationId,
                user,
                "Acer palmatum",
                0
        ));
        Integer userId = user.getId();

        entityManager.flush();
        entityManager.clear();
        userRepository.deleteById(userId);
        userRepository.flush();

        assertFalse(userRepository.existsById(userId));
        assertEquals(0, countRowsForUser("observations", userId));
        assertEquals(0, countRowsForUser("user_challenge_progress", userId));
        assertEquals(0, countRowsForUser("user_achievements", userId));
    }

    private User createUser(String prefix) {
        return userRepository.saveAndFlush(User.socialUser(
                prefix + UUID.randomUUID().toString().substring(0, 8),
                UUID.randomUUID() + "@example.com"
        ));
    }

    private UUID insertObservation(User user, String scientificName, int offsetSeconds) {
        UUID observationId = UUID.randomUUID();
        Instant occurredAt = OCCURRED_AT.plusSeconds(offsetSeconds);
        jdbcTemplate.update(
                """
                insert into observations (
                    id, user_id, idempotency_key, identification_id,
                    selected_candidate_index, identification_provider,
                    selected_scientific_name, selected_scientific_name_without_author,
                    latitude, longitude, accuracy_meters, captured_at,
                    location_measured_at, created_at, updated_at
                ) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                observationId,
                user.getId(),
                observationId.toString(),
                UUID.randomUUID(),
                0,
                "PLANTNET",
                scientificName,
                scientificName,
                37.0,
                127.0,
                5.0,
                Timestamp.from(occurredAt),
                Timestamp.from(occurredAt),
                Timestamp.from(occurredAt),
                Timestamp.from(occurredAt)
        );
        return observationId;
    }

    private UUID insertOpinion(User user, UUID observationId, int offsetSeconds) {
        UUID opinionId = UUID.randomUUID();
        Instant occurredAt = OCCURRED_AT.plusSeconds(offsetSeconds);
        jdbcTemplate.update(
                """
                insert into community_identification_opinions (
                    id, observation_id, user_id, taxon_id, scientific_name,
                    created_at, updated_at
                ) values (?, ?, ?, ?, ?, ?, ?)
                """,
                opinionId,
                observationId,
                user.getId(),
                1L,
                "Acer palmatum",
                Timestamp.from(occurredAt),
                Timestamp.from(occurredAt)
        );
        return opinionId;
    }

    private ObservationCreatedActivity observationActivity(
            UUID observationId,
            User user,
            String scientificName,
            int offsetSeconds
    ) {
        return new ObservationCreatedActivity(
                observationId,
                user.getId(),
                scientificName,
                OCCURRED_AT.plusSeconds(offsetSeconds)
        );
    }

    private CommunityIdentificationCreatedActivity identificationActivity(
            UUID opinionId,
            User user,
            User observer,
            UUID observationId,
            int offsetSeconds
    ) {
        return new CommunityIdentificationCreatedActivity(
                opinionId,
                user.getId(),
                observationId,
                observer.getId(),
                OCCURRED_AT.plusSeconds(offsetSeconds)
        );
    }

    private long countRows(String tableName) {
        Long count = jdbcTemplate.queryForObject(
                "select count(*) from " + tableName,
                Long.class
        );
        return count == null ? 0 : count;
    }

    private long countRowsForUser(String tableName, Integer userId) {
        Long count = jdbcTemplate.queryForObject(
                "select count(*) from " + tableName + " where user_id = ?",
                Long.class,
                userId
        );
        return count == null ? 0 : count;
    }

    private int countMappedChallengeRows(String tableName) {
        Integer tableCount = jdbcTemplate.queryForObject(
                """
                select count(*)
                from information_schema.tables
                where lower(table_name) = ?
                """,
                Integer.class,
                tableName
        );
        return tableCount == null ? 0 : tableCount;
    }
}
