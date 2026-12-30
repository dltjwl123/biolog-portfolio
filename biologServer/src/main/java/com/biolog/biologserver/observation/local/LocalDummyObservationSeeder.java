package com.biolog.biologserver.observation.local;


import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;

@Configuration(proxyBeanMethods = false)
@Profile("local")
@EnableConfigurationProperties(LocalDummyObservationProperties.class)
public class LocalDummyObservationSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(LocalDummyObservationSeeder.class);

    private final LocalDummyObservationStore store;
    private final LocalDummyObservationProperties properties;
    private final TransactionTemplate transactionTemplate;

    LocalDummyObservationSeeder(
            LocalDummyObservationStore store,
            LocalDummyObservationProperties properties,
            TransactionTemplate transactionTemplate
    ) {
        this.store = store;
        this.properties = properties;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        if (!store.isPostgreSql()) {
            log.info("PostgreSQL이 아니므로 로컬 더미 관찰 데이터 생성을 건너뜁니다.");
            return;
        }

        Instant startedAt = Instant.now();
        ReconciliationResult result = transactionTemplate.execute(status -> reconcile());
        if (result == null) {
            throw new IllegalStateException("로컬 더미 관찰 데이터 보정 결과가 없습니다.");
        }

        long elapsedMillis = Duration.between(startedAt, Instant.now()).toMillis();
        log.info(
                "로컬 더미 관찰 데이터 보정 완료: 추가={}, 삭제={}, 최종={}, 소요={}ms",
                result.inserted(),
                result.deleted(),
                result.finalCount(),
                elapsedMillis
        );
    }

    private ReconciliationResult reconcile() {
        store.acquireTransactionLock();
        int userId = store.findOrCreateDummyUserId();
        int deleted = 0;
        LocalDummyObservationStore.DummyObservationState current = store.findState(userId);
        long target = properties.observationCount();
        int inserted = 0;

        if (current.count() < target) {
            long missing = target - current.count();
            long firstSequence = current.maximumSequence() + 1;
            inserted = store.insertObservations(
                    userId,
                    firstSequence,
                    firstSequence + missing - 1
            );
        } else if (current.count() > target) {
            deleted += store.deleteHighestSequenceObservations(
                    userId,
                    current.count() - target
            );
        }

        LocalDummyObservationStore.DummyObservationState reconciled = store.findState(userId);
        if (reconciled.count() != target) {
            throw new IllegalStateException(
                    "로컬 더미 관찰 데이터 건수가 목표와 일치하지 않습니다. target="
                            + target + ", actual=" + reconciled.count()
            );
        }
        if (inserted > 0 || deleted > 0) {
            store.analyzeObservations();
        }
        return new ReconciliationResult(inserted, deleted, reconciled.count());
    }

    private record ReconciliationResult(int inserted, int deleted, long finalCount) {
    }
}
