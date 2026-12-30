package com.biolog.biologserver.admin.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class UserSanctionRepository {
    private final JdbcTemplate jdbc;

    public UserSanctionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }
    public record Sanction(UUID id, String actor, String action, String reason, Instant createdAt, Instant blockedUntil) {}

    public void insert(UUID id, int userId, String actor, String action, String reason, UUID deletionRequestId, Instant createdAt) {
        insert(id, userId, actor, action, reason, deletionRequestId, createdAt, null);
    }

    public void insert(UUID id, int userId, String actor, String action, String reason, UUID deletionRequestId, Instant createdAt, Instant blockedUntil) {
        jdbc.update("insert into user_sanctions(id, target_user_id, actor, action, reason, deletion_request_id, created_at, blocked_until) values (?, ?, ?, ?, ?, ?, ?, ?)",
                id, userId, actor, action, reason, deletionRequestId, Timestamp.from(createdAt), blockedUntil == null ? null : Timestamp.from(blockedUntil));
    }

    public List<Sanction> findAllByUserId(int userId) {
        return jdbc.query("select id, actor, action, reason, created_at, blocked_until from user_sanctions where target_user_id = ? order by created_at desc",
                (rs, row) -> new Sanction(rs.getObject("id", UUID.class), rs.getString("actor"), rs.getString("action"),
                        rs.getString("reason"), rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("blocked_until") == null ? null : rs.getTimestamp("blocked_until").toInstant()), userId);
    }

    public Optional<String> findLatestDeletionStatus(int userId) {
        return jdbc.query("select r.status from user_sanctions s join account_deletion_requests r "
                + "on s.deletion_request_id = r.id where s.target_user_id = ? order by s.created_at desc limit 1",
                (rs, row) -> rs.getString(1), userId).stream().findFirst();
    }

    public void anonymizeForUser(int userId, Instant expiresAt) {
        jdbc.update("update user_sanctions set reason = null, retention_expires_at = ? where target_user_id = ?", Timestamp.from(expiresAt), userId);
    }

    public void deleteExpired(Instant now) {
        jdbc.update("delete from user_sanctions where retention_expires_at < ?", Timestamp.from(now));
    }
}
