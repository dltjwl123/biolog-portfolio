package com.biolog.biologserver.admin.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.time.Instant;
import java.sql.Timestamp;

@Repository
public class AdminUserRepository {
    private final JdbcTemplate jdbc;

    public AdminUserRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }
    public record UserSnapshot(Integer id, String nickname, boolean blocked, boolean deleted, Instant blockedUntil) {}

    private UserSnapshot snapshot(java.sql.ResultSet rs) throws java.sql.SQLException {
        Timestamp until = rs.getTimestamp("blocked_until");
        Instant deadline = until == null ? null : until.toInstant();
        boolean blocked = rs.getBoolean("blocked") && (deadline == null || deadline.isAfter(Instant.now()));
        return new UserSnapshot(rs.getInt("id"), rs.getString("nickname"), blocked,
                rs.getTimestamp("deleted_at") != null, blocked ? deadline : null);
    }

    public List<UserSnapshot> search(String term, int limit, long offset) {
        Integer userId = term.matches("[0-9]{1,9}") ? Integer.valueOf(term) : -1;
        String escaped = term.replace("!", "!!").replace("%", "!%").replace("_", "!_");
        return jdbc.query("select id, nickname, blocked, blocked_until, deleted_at from users where "
                + "(cast(id as integer) = ? or lower(nickname) like lower(?) escape '!') "
                + "order by id desc limit ? offset ?", (rs, row) -> snapshot(rs),
                userId, "%" + escaped + "%", limit, offset);
    }

    public Optional<UserSnapshot> findById(int id) {
        return jdbc.query("select id, nickname, blocked, blocked_until, deleted_at from users where id = ?",
                (rs, row) -> snapshot(rs), id).stream().findFirst();
    }

    public Optional<Boolean> findActiveBlockedStateForUpdate(int id) {
        return jdbc.query("select blocked from users where id = ? and deleted_at is null for update",
                (rs, row) -> rs.getBoolean(1), id).stream().findFirst();
    }

    public void updateBlockedAndInvalidateCredentials(int id, boolean blocked, Instant blockedUntil) {
        jdbc.update("update users set blocked = ?, blocked_until = ?, credential_version = credential_version + 1, row_version = row_version + 1 where id = ?",
                blocked, blockedUntil == null ? null : Timestamp.from(blockedUntil), id);
    }
}
