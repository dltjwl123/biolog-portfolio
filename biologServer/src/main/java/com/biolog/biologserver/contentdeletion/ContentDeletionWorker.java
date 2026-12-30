package com.biolog.biologserver.contentdeletion;

import com.biolog.biologserver.accountdeletion.service.UserObjectStorageCleaner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class ContentDeletionWorker {
    private static final Logger LOG = LoggerFactory.getLogger(ContentDeletionWorker.class);
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final UserObjectStorageCleaner cleaner;
    public ContentDeletionWorker(JdbcTemplate jdbc, TransactionTemplate transactions, UserObjectStorageCleaner cleaner) {
        this.jdbc = jdbc; this.transactions = transactions; this.cleaner = cleaner;
    }

    @Async("contentDeletionExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void afterCommit(ContentDeletionRequested event) { process(event.requestId()); }

    @Scheduled(fixedDelayString = "${app.content-deletion.retry-delay-ms:3600000}")
    public void retryPendingRequests() {
        jdbc.queryForList("select id from content_deletion_requests where status = 'PENDING' "
                + "or (status = 'PROCESSING' and last_attempt_at < ?)", UUID.class,
                Timestamp.from(Instant.now().minus(1, ChronoUnit.HOURS))).forEach(this::process);
    }

    public void process(UUID id) {
        Claim claim = transactions.execute(status -> {
            List<Claim> records = jdbc.query("select object_prefix, attempt_count from content_deletion_requests "
                    + "where id = ? and (status = 'PENDING' or last_attempt_at < ?) for update",
                    (row, index) -> new Claim(row.getString(1), row.getInt(2) + 1, UUID.randomUUID()),
                    id, Timestamp.from(Instant.now().minus(1, ChronoUnit.HOURS)));
            if (records.isEmpty()) return null;
            Claim record = records.getFirst();
            jdbc.update("update content_deletion_requests set status = 'PROCESSING', attempt_count = ?, "
                    + "last_attempt_at = ?, attempt_token = ? where id = ?",
                    record.attempt(), Timestamp.from(Instant.now()), record.token(), id);
            return record;
        });
        if (claim == null) return;
        LOG.info("content_cleanup_start requestId={} attempt={}", id, claim.attempt());
        try {
            cleaner.deleteObjectPrefix(claim.prefix(), id, "CONTENT", claim.attempt());
            transactions.executeWithoutResult(status -> jdbc.update(
                    "delete from content_deletion_requests where id = ? and attempt_token = ?", id, claim.token()));
            LOG.info("content_cleanup_complete requestId={} attempt={}", id, claim.attempt());
        } catch (RuntimeException failure) {
            transactions.executeWithoutResult(status -> jdbc.update(
                    "update content_deletion_requests set status = 'PENDING' where id = ? and attempt_token = ?",
                    id, claim.token()));
            LOG.error("content_cleanup_failed requestId={} attempt={} exceptionType={}",
                    id, claim.attempt(), failure.getClass().getSimpleName());
        }
    }
    private record Claim(String prefix, int attempt, UUID token) {}
}
