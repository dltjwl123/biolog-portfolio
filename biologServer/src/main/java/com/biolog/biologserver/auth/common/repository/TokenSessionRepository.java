package com.biolog.biologserver.auth.common.repository;

import com.biolog.biologserver.auth.common.domain.AuthSession;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public class TokenSessionRepository {
    private final JdbcTemplate jdbc;

    public TokenSessionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(AuthSession session) {
        jdbc.update("insert into auth_sessions(id, kind, subject_id, credential_version, expires_at) values (?, ?, ?, ?, ?)",
                session.id(), session.kind(), session.subject(), session.version(), Timestamp.from(session.expiresAt()));
    }

    public Optional<UUID> findSessionIdByRefreshHash(String hash) {
        return jdbc.query("select session_id from auth_refresh_tokens where token_hash = ?",
                (rs, row) -> rs.getObject(1, UUID.class), hash).stream().findFirst();
    }

    public Optional<AuthSession> findByIdForUpdate(UUID id) {
        return jdbc.query("select * from auth_sessions where id = ? for update",
                (rs, row) -> new AuthSession(rs.getObject("id", UUID.class), rs.getString("kind"),
                        rs.getString("subject_id"), rs.getInt("credential_version"),
                        rs.getTimestamp("expires_at").toInstant()), id).stream().findFirst();
    }

    public boolean isRefreshUsed(String hash) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select used from auth_refresh_tokens where token_hash = ?", Boolean.class, hash));
    }

    public void markRefreshUsed(String hash) {
        jdbc.update("update auth_refresh_tokens set used = true where token_hash = ?", hash);
    }

    public void insertRefresh(String hash, UUID sessionId) {
        jdbc.update("insert into auth_refresh_tokens(token_hash, session_id, used) values (?, ?, false)", hash, sessionId);
    }

    public boolean existsActive(UUID id, String kind, String subject, int version, Instant now) {
        Integer count = jdbc.queryForObject("select count(*) from auth_sessions where id = ? and kind = ? "
                        + "and subject_id = ? and credential_version = ? and revoked = false and expires_at > ?",
                Integer.class, id, kind, subject, version, Timestamp.from(now));
        return count != null && count > 0;
    }

    public void revoke(UUID id) { jdbc.update("update auth_sessions set revoked = true where id = ?", id); }

    public void revokeAll(String kind, String subject) {
        jdbc.update("update auth_sessions set revoked = true where kind = ? and subject_id = ?", kind, subject);
    }

    public void revokeByRefreshHash(String kind, String hash) {
        jdbc.update("update auth_sessions set revoked = true where kind = ? and id in "
                + "(select session_id from auth_refresh_tokens where token_hash = ?)", kind, hash);
    }

    public void deleteExpired(Instant now) {
        jdbc.update("delete from auth_sessions where expires_at < ?", Timestamp.from(now));
    }

    public void deleteAll(String kind, String subject) {
        jdbc.update("delete from auth_sessions where kind = ? and subject_id = ?", kind, subject);
    }
}
