package com.biolog.biologserver.contentdeletion;

import com.biolog.biologserver.moderation.domain.ModerationStatus;
import com.biolog.biologserver.moderation.domain.ModerationTargetType;
import com.biolog.biologserver.moderation.repository.ModerationCaseRepository;
import com.biolog.biologserver.storage.config.S3StorageProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.sql.Timestamp;
import java.util.UUID;

@Service
public class ContentDeletionService {
    private final JdbcTemplate jdbc;
    private final ModerationCaseRepository cases;
    private final S3StorageProperties storage;
    private final ApplicationEventPublisher events;

    public ContentDeletionService(JdbcTemplate jdbc, ModerationCaseRepository cases,
            S3StorageProperties storage, ApplicationEventPublisher events) {
        this.jdbc = jdbc; this.cases = cases; this.storage = storage; this.events = events;
    }

    @Transactional
    public void deleteOpinion(UUID id) {
        anonymize(ModerationTargetType.IDENTIFICATION_OPINION, id);
        jdbc.update("delete from community_identification_opinions where id = ?", id);
    }

    @Transactional
    public void deleteObservation(UUID id, Integer ownerId) {
        anonymize(ModerationTargetType.OBSERVATION, id);
        jdbc.queryForList("select id from community_identification_opinions where observation_id = ?",
                UUID.class, id).forEach(opinionId -> anonymize(ModerationTargetType.IDENTIFICATION_OPINION, opinionId));
        UUID requestId = UUID.randomUUID();
        String prefix = storage.pathPrefix() + "/observations/" + ownerId + "/" + id + "/";
        jdbc.update("insert into content_deletion_requests "
                + "(id, observation_id, owner_id, object_prefix, status, attempt_count, requested_at) "
                + "values (?, ?, ?, ?, 'PENDING', 0, ?)",
                requestId, id, ownerId, prefix, Timestamp.from(Instant.now()));
        jdbc.update("delete from observations where id = ?", id);
        events.publishEvent(new ContentDeletionRequested(requestId));
    }

    private void anonymize(ModerationTargetType type, UUID id) {
        cases.findByTargetTypeAndTargetId(type, id.toString()).ifPresent(record -> {
            record.anonymizeForRetention("{\"deleted\":true}", Instant.now().plus(3 * 365L, ChronoUnit.DAYS));
            record.changeStatus(ModerationStatus.DELETED);
            jdbc.update("update content_reports set reporter_id = null, description = null where case_id = ?", record.getId());
            jdbc.update("update moderation_actions set note = null where case_id = ?", record.getId());
        });
        cases.flush();
    }
}
