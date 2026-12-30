package com.biolog.biologserver.challenge.service;

import com.biolog.biologserver.challenge.domain.ObservationCreatedActivity;
import com.biolog.biologserver.challenge.dto.ChallengeUpdates;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
class ChallengeConcurrencyIntegrationTests {
    private static final Instant OCCURRED_AT = Instant.parse("2026-09-01T01:00:00Z");

    @Autowired
    private ChallengeService challengeService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void concurrentObservationsUnlockThresholdExactlyOnce() throws Exception {
        User user = createUser("동시도전테스트");
        for (int index = 0; index < 4; index++) {
            insertObservation(user.getId(), "Acer palmatum", index);
        }
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<ChallengeUpdates> first = executor.submit(() -> {
                start.await();
                return saveAndProcessObservation(user.getId(), 4);
            });
            Future<ChallengeUpdates> second = executor.submit(() -> {
                start.await();
                return saveAndProcessObservation(user.getId(), 5);
            });
            start.countDown();

            long unlockCount = List.of(first.get(), second.get())
                    .stream()
                    .flatMap(updates -> updates.newlyUnlocked().stream())
                    .filter(unlocked -> "OBSERVATION_5".equals(unlocked.code()))
                    .count();

            assertEquals(1, unlockCount);
            assertEquals(1L, achievementCount(user.getId(), "OBSERVATION_5"));
        } finally {
            executor.shutdownNow();
            deleteUserChallengeData(user.getId());
        }
    }

    @Test
    void sourceActivityAndAchievementRollBackTogether() {
        User user = createUser("롤백도전테스트");
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        try {
            assertThrows(IllegalStateException.class, () -> transactionTemplate.execute(status -> {
                UUID observationId = insertObservation(user.getId(), "Acer palmatum", 0);
                challengeService.process(new ObservationCreatedActivity(
                        observationId,
                        user.getId(),
                        "Acer palmatum",
                        OCCURRED_AT
                ));
                throw new IllegalStateException("rollback");
            }));

            assertEquals(0, jdbcTemplate.queryForObject(
                    "select count(*) from observations where user_id = ?",
                    Long.class,
                    user.getId()
            ));
            assertEquals(0, jdbcTemplate.queryForObject(
                    "select count(*) from user_achievements where user_id = ?",
                    Long.class,
                    user.getId()
            ));
        } finally {
            deleteUserChallengeData(user.getId());
        }
    }

    private ChallengeUpdates saveAndProcessObservation(Integer userId, int offsetSeconds) {
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        ChallengeUpdates updates = transactionTemplate.execute(status -> {
            UUID observationId = insertObservation(userId, "Acer palmatum", offsetSeconds);
            return challengeService.process(new ObservationCreatedActivity(
                    observationId,
                    userId,
                    "Acer palmatum",
                    OCCURRED_AT.plusSeconds(offsetSeconds)
            ));
        });
        if (updates == null) {
            throw new IllegalStateException("도전과제 처리 결과가 없습니다.");
        }
        return updates;
    }

    private User createUser(String prefix) {
        return userRepository.saveAndFlush(User.socialUser(
                prefix + UUID.randomUUID().toString().substring(0, 8),
                UUID.randomUUID() + "@example.com"
        ));
    }

    private UUID insertObservation(Integer userId, String scientificName, int offsetSeconds) {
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
                userId,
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

    private long achievementCount(Integer userId, String challengeCode) {
        Long count = jdbcTemplate.queryForObject(
                """
                select count(*)
                from user_achievements
                where user_id = ? and challenge_code = ?
                """,
                Long.class,
                userId,
                challengeCode
        );
        return count == null ? 0 : count;
    }

    private void deleteUserChallengeData(Integer userId) {
        jdbcTemplate.update(
                "delete from user_challenge_activity_receipts where user_id = ?",
                userId
        );
        jdbcTemplate.update("delete from user_challenge_progress where user_id = ?", userId);
        jdbcTemplate.update("delete from user_achievements where user_id = ?", userId);
        jdbcTemplate.update(
                "delete from community_identification_opinions where user_id = ?",
                userId
        );
        jdbcTemplate.update("delete from observations where user_id = ?", userId);
        jdbcTemplate.update("delete from users where id = ?", userId);
    }
}
