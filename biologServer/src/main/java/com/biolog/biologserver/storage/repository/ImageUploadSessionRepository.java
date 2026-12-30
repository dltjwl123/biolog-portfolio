package com.biolog.biologserver.storage.repository;

import com.biolog.biologserver.storage.domain.ImageUploadSession;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public class ImageUploadSessionRepository {
    private final JdbcTemplate jdbc;

    public ImageUploadSessionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void create(UUID id, Integer userId, String purpose, String manifest, Instant expiresAt) {
        jdbc.update("INSERT INTO image_upload_sessions(id,user_id,purpose,manifest,status,expires_at) VALUES(?,?,?,?,?,?)",
                id, userId, purpose, manifest, "ISSUED", Timestamp.from(expiresAt));
    }

    public boolean tryClaim(UUID id, Integer userId, String purpose, String fingerprint, Instant now) {
        // One conditional update ensures only one request can claim the same issued session.
        return jdbc.update("UPDATE image_upload_sessions SET status='PROCESSING', request_fingerprint=? "
                        + "WHERE id=? AND user_id=? AND purpose=? AND status='ISSUED' AND expires_at>?",
                fingerprint, id, userId, purpose, Timestamp.from(now)) == 1;
    }

    public Optional<ImageUploadSession> findActiveOwned(UUID id, Integer userId, String purpose, Instant now) {
        return jdbc.query("SELECT status,manifest,request_fingerprint,response_json "
                        + "FROM image_upload_sessions WHERE id=? AND user_id=? AND purpose=? AND expires_at>?",
                (row, index) -> new ImageUploadSession(row.getString(1), row.getString(2),
                        row.getString(3), row.getString(4)), id, userId, purpose, Timestamp.from(now))
                .stream().findFirst();
    }

    public String findManifestById(UUID id) {
        return jdbc.queryForObject("SELECT manifest FROM image_upload_sessions WHERE id=?", String.class, id);
    }

    public void markConsumed(UUID id, String response) {
        jdbc.update("UPDATE image_upload_sessions SET status='CONSUMED', response_json=? WHERE id=?", response, id);
    }

    public void releaseClaim(UUID id) {
        jdbc.update("UPDATE image_upload_sessions SET status='ISSUED', request_fingerprint=NULL "
                + "WHERE id=? AND status='PROCESSING'", id);
    }

    public int deleteExpired(Instant now) {
        return jdbc.update("DELETE FROM image_upload_sessions WHERE expires_at<?", Timestamp.from(now));
    }
}
