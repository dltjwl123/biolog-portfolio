package com.biolog.biologserver.auth.common.service;

import com.biolog.biologserver.auth.common.domain.AuthSession;
import com.biolog.biologserver.auth.common.repository.TokenSessionRepository;

import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import java.util.function.Predicate;

/** Refresh credentials are opaque; only their hashes and session lineage are persisted. */
@Service
public class TokenSessionStore {
    private final TokenSessionRepository repository;
    private final TransactionTemplate transactions;
    private final SecureRandom random = new SecureRandom();

    public TokenSessionStore(TokenSessionRepository repository, PlatformTransactionManager manager) {
        this.repository = repository;
        transactions = new TransactionTemplate(manager);
        transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public record Issued(AuthSession session, String refreshToken) {}

    public Issued create(String kind, String subject, int version, long lifetimeSeconds) {
        AuthSession session = new AuthSession(UUID.randomUUID(), kind, subject, version,
                Instant.now().plusSeconds(lifetimeSeconds).truncatedTo(java.time.temporal.ChronoUnit.MICROS));
        repository.insert(session);
        return issue(session);
    }

    public Issued rotate(String token, String kind, Predicate<AuthSession> eligible) {
        // Failure is returned, rather than thrown inside the transaction, so replay revocation commits.
        Issued result = transactions.execute(status -> {
            String tokenHash = hash(token);
            var id = repository.findSessionIdByRefreshHash(tokenHash);
            if (id.isEmpty()) return null;
            var locked = repository.findByIdForUpdate(id.get());
            if (locked.isEmpty()) return null;
            AuthSession session = locked.get();
            if (!kind.equals(session.kind())) return null;
            boolean used = repository.isRefreshUsed(tokenHash);
            if (used || !active(session.id(), kind, session.subject(), session.version()) || !eligible.test(session)) {
                revoke(session.id());
                return null;
            }
            repository.markRefreshUsed(tokenHash);
            return issue(session);
        });
        if (result == null) throw unauthorized();
        return result;
    }

    public boolean active(UUID id, String kind, String subject, int version) {
        return repository.existsActive(id, kind, subject, version, Instant.now());
    }

    public void revoke(UUID id) { repository.revoke(id); }

    public void revokeAll(String kind, String subject) { repository.revokeAll(kind, subject); }

    public void logout(String token, String kind) { repository.revokeByRefreshHash(kind, hash(token)); }

    public void deleteAll(String kind, String subject) { repository.deleteAll(kind, subject); }

    @Scheduled(fixedDelayString = "${app.auth.session-cleanup-delay-ms:3600000}")
    public void cleanup() { repository.deleteExpired(Instant.now()); }

    private Issued issue(AuthSession session) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        repository.insertRefresh(hash(token), session.id());
        return new Issued(session, token);
    }

    public static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required", exception);
        }
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 만료되었습니다. 다시 로그인해주세요.");
    }
}
