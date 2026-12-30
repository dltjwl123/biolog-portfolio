package com.biolog.biologserver.storage.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;

class ImageUploadSessionRepositoryTests {
    private ImageUploadSessionRepository repository;
    private TransactionTemplate transactions;

    @BeforeEach
    void setup() {
        var dataSource = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE image_upload_sessions(id uuid PRIMARY KEY,user_id integer,purpose varchar(20),"
                + "manifest text,status varchar(16),expires_at timestamp with time zone,"
                + "request_fingerprint varchar(64),response_json text)");
        repository = new ImageUploadSessionRepository(jdbc);
        transactions = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    @Test
    void onlyOneConcurrentRequestCanClaimASession() throws Exception {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        repository.create(id, 7, "PROFILE", "{}", now.plusSeconds(600));
        var barrier = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                barrier.await();
                return repository.tryClaim(id, 7, "PROFILE", "first", now);
            });
            var second = executor.submit(() -> {
                barrier.await();
                return repository.tryClaim(id, 7, "PROFILE", "second", now);
            });
            assertThat(first.get() ^ second.get()).isTrue();
        }
        assertThat(repository.findActiveOwned(id, 7, "PROFILE", now).orElseThrow().status())
                .isEqualTo("PROCESSING");
    }

    @Test
    void consumedReceiptParticipatesInCallerTransactionAndRollsBack() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        repository.create(id, 7, "PROFILE", "{}", now.plusSeconds(600));
        assertThat(repository.tryClaim(id, 7, "PROFILE", "request", now)).isTrue();
        transactions.executeWithoutResult(status -> {
            repository.markConsumed(id, "response");
            assertThat(repository.findActiveOwned(id, 7, "PROFILE", now).orElseThrow().status())
                    .isEqualTo("CONSUMED");
            status.setRollbackOnly();
        });
        var session = repository.findActiveOwned(id, 7, "PROFILE", now).orElseThrow();
        assertThat(session.status()).isEqualTo("PROCESSING");
        assertThat(session.response()).isNull();
        repository.releaseClaim(id);
        assertThat(repository.tryClaim(id, 7, "PROFILE", "retry", now)).isTrue();
    }

    @Test
    void ownershipPurposeExpiryAndCleanupUseTheSameBoundaries() {
        Instant now = Instant.now();
        UUID active = UUID.randomUUID();
        UUID expired = UUID.randomUUID();
        repository.create(active, 7, "IDENTIFICATION", "manifest", now.plusSeconds(600));
        repository.create(expired, 7, "IDENTIFICATION", "{}", now.minusSeconds(1));
        assertThat(repository.tryClaim(active, 8, "IDENTIFICATION", "request", now)).isFalse();
        assertThat(repository.tryClaim(active, 7, "PROFILE", "request", now)).isFalse();
        assertThat(repository.tryClaim(expired, 7, "IDENTIFICATION", "request", now)).isFalse();
        assertThat(repository.findActiveOwned(active, 8, "IDENTIFICATION", now)).isEmpty();
        assertThat(repository.findActiveOwned(active, 7, "PROFILE", now)).isEmpty();
        assertThat(repository.findActiveOwned(expired, 7, "IDENTIFICATION", now)).isEmpty();
        assertThat(repository.findManifestById(active)).isEqualTo("manifest");
        assertThat(repository.deleteExpired(now)).isEqualTo(1);
        assertThat(repository.findActiveOwned(active, 7, "IDENTIFICATION", now)).isPresent();
    }
}
