package com.biolog.biologserver.accountdeletion.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public class AccountDeletionCleanupRepository {
    private final JdbcTemplate jdbc;

    public AccountDeletionCleanupRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void purgeExpiredRecords(Instant authenticationCutoff, Instant now) {
        jdbc.update(
                "delete from email_verification where expires_at < ?",
                Timestamp.from(authenticationCutoff)
        );
        jdbc.update(
                "delete from password_reset_request where expires_at < ?",
                Timestamp.from(authenticationCutoff)
        );
        jdbc.update(
                "delete from kakao_login_ticket where expires_at < ?",
                Timestamp.from(authenticationCutoff)
        );
        jdbc.update(
                "delete from content_reports where case_id in "
                    + "(select id from moderation_cases where retention_expires_at < ?)",
                Timestamp.from(now)
        );
        jdbc.update(
                "delete from moderation_actions where case_id in "
                    + "(select id from moderation_cases where retention_expires_at < ?)",
                Timestamp.from(now)
        );
        jdbc.update(
                "delete from moderation_cases where retention_expires_at < ?",
                Timestamp.from(now)
        );
    }

    public List<UUID> findModerationCaseIdsForUser(Integer userId) {
        return jdbc.queryForList(
                "select id from moderation_cases where "
                        + "(target_type = 'OBSERVATION' and target_id in "
                        + "(select cast(id as varchar) from observations where user_id = ?)) "
                        + "or (target_type = 'IDENTIFICATION_OPINION' and target_id in "
                        + "(select cast(id as varchar) from community_identification_opinions where user_id = ? "
                        + "or observation_id in (select id from observations where user_id = ?))) "
                        + "or (target_type in ('PROFILE_NICKNAME', 'PROFILE_PHOTO') and target_id like ?)",
                UUID.class,
                userId,
                userId,
                userId,
                userId + ":%"
        );
    }

    public void anonymizeReportsForCase(UUID caseId) {
        jdbc.update("update content_reports set reporter_id = null, description = null where case_id = ?", caseId);
        jdbc.update("update moderation_actions set note = null where case_id = ?", caseId);
    }

    public void anonymizeReportsByReporter(Integer userId) {
        jdbc.update(
                "update content_reports set reporter_id = null, description = null where reporter_id = ?",
                userId
        );
    }

    public void deletePushReceiptChecksForUser(Integer userId) {
        jdbc.update(
                "delete from push_receipt_checks where push_token_id in "
                        + "(select id from push_tokens where user_id = ?) "
                        + "or notification_id in (select id from notifications "
                        + "where recipient_id = ? or actor_id = ?)",
                userId,
                userId,
                userId
        );
    }
}
