package com.biolog.biologserver.admin.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class AdminLoginCodeRepository {
    private final JdbcTemplate jdbc;

    public AdminLoginCodeRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }
    public record Code(String hash, Instant expiresAt, Instant sentAt, int attempts, boolean used) {}

    public List<String> findAllEmails() {
        return jdbc.query("select email from admin_login_codes", (rs, row) -> rs.getString(1));
    }

    public boolean existsByEmail(String email) {
        Integer count = jdbc.queryForObject("select count(*) from admin_login_codes where email = ?", Integer.class, email);
        return count != null && count > 0;
    }

    public void insertPlaceholder(String email) {
        jdbc.update("insert into admin_login_codes(email, code_hash, expires_at, sent_at, attempts, used) values (?, '', ?, ?, 0, true)",
                email, Timestamp.from(Instant.EPOCH), Timestamp.from(Instant.EPOCH));
    }

    public Optional<Code> findByEmailForUpdate(String email) {
        return jdbc.query("select * from admin_login_codes where email = ? for update", (rs, row) ->
                new Code(rs.getString("code_hash"), rs.getTimestamp("expires_at").toInstant(),
                        rs.getTimestamp("sent_at").toInstant(), rs.getInt("attempts"), rs.getBoolean("used")), email)
                .stream().findFirst();
    }

    public void replace(String email, String hash, Instant expiresAt, Instant sentAt) {
        jdbc.update("update admin_login_codes set code_hash = ?, expires_at = ?, sent_at = ?, attempts = 0, used = false where email = ?",
                hash, Timestamp.from(expiresAt), Timestamp.from(sentAt), email);
    }

    public void incrementAttempts(String email) {
        jdbc.update("update admin_login_codes set attempts = attempts + 1 where email = ?", email);
    }

    public void markUsed(String email) { jdbc.update("update admin_login_codes set used = true where email = ?", email); }
}
