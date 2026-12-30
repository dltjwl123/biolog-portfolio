package com.biolog.biologserver.admin.service;

import com.biolog.biologserver.admin.repository.AdminAccountRepository;
import com.biolog.biologserver.admin.repository.AdminLoginCodeRepository;
import com.biolog.biologserver.auth.common.service.JwtService;
import com.biolog.biologserver.auth.common.service.TokenSessionStore;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

@Service
public class AdminAuthService {
    private final AdminAccountRepository accounts;
    private final AdminLoginCodeRepository codes;
    private final PasswordEncoder passwords;
    private final TokenSessionStore sessions;
    private final JwtService jwt;
    private final Set<String> allowedEmails;
    private final TransactionTemplate transactions;
    private final AdminLoginMailService mail;
    private final SecureRandom random = new SecureRandom();
    private final Cache<String, AtomicInteger> attempts = Caffeine.newBuilder()
            .maximumSize(10000).expireAfterWrite(Duration.ofMinutes(15)).build();

    public record Admin(UUID id, String email) {}
    public record Login(Admin admin, String accessToken, String refreshToken, long seconds, java.time.Instant expiresAt) {}

    public AdminAuthService(AdminAccountRepository accounts, AdminLoginCodeRepository codes, PasswordEncoder passwords, TokenSessionStore sessions, JwtService jwt,
            PlatformTransactionManager manager, AdminLoginMailService mail,
            @Value("${app.admin.allowed-emails:}") String allowedEmails) {
        this.accounts = accounts; this.codes = codes; this.passwords = passwords; this.sessions = sessions; this.jwt = jwt; this.mail = mail;
        this.allowedEmails = Arrays.stream(allowedEmails.split(",")).map(AdminAuthService::normalize)
                .filter(value -> !value.isEmpty()).collect(Collectors.toUnmodifiableSet());
        transactions = new TransactionTemplate(manager);
        transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    public void revokeExcludedAdministrators() {
        transactions.executeWithoutResult(status -> {
            var admins = accounts.findAll();
            for (var admin : admins) {
                if (!allowedEmails.contains(normalize(admin.email())) || disabled(admin.email()))
                    sessions.revokeAll("ADMIN", admin.id().toString());
            }
            var emails = codes.findAllEmails();
            for (String email : emails) {
                if (!allowedEmails.contains(email) || disabled(email))
                    codes.markUsed(email);
            }
        });
    }

    public void requestCode(String email, String address) {
        String normalized = normalize(email);
        rateLimit("code-ip:" + address, 30);
        rateLimit("code-account:" + TokenSessionStore.hash(normalized), 10);
        // The same response is returned for unknown, disabled and throttled addresses.
        if (!allowedEmails.contains(normalized)) return;
        ensureCodeRow(normalized);
        String code = transactions.execute(status -> {
            var row = codes.findByEmailForUpdate(normalized).orElseThrow();
            if (row.sentAt().plusSeconds(60).isAfter(Instant.now()) || disabled(normalized)) return null;
            String generated = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
            Instant now = Instant.now();
            codes.replace(normalized, passwords.encode(generated), now.plusSeconds(180), now);
            return generated;
        });
        if (code != null) mail.sendCode(normalized, code);
    }

    public Login login(String email, String code, String address) {
        String normalized = normalize(email);
        rateLimit("ip:" + address, 30);
        rateLimit("account:" + TokenSessionStore.hash(normalized), 10);
        if (!allowedEmails.contains(normalized)) throw unauthorized();
        // Returning failure lets failed-attempt counters commit before sending a 401.
        Login result = transactions.execute(status -> {
            var row = codes.findByEmailForUpdate(normalized).orElse(null);
            if (row == null) return null;
            if (row.used() || row.attempts() >= 5 || !row.expiresAt().isAfter(Instant.now()) || disabled(normalized)) return null;
            codes.incrementAttempts(normalized);
            if (code == null || !code.matches("[0-9]{6}") || !passwords.matches(code, row.hash())) return null;
            codes.markUsed(normalized);
            var existing = accounts.findByEmail(normalized);
            Admin admin;
            if (existing.isEmpty()) {
                admin = new Admin(UUID.randomUUID(), normalized);
                accounts.insert(admin.id(), normalized);
            } else admin = new Admin(existing.get().id(), existing.get().email());
            return response(admin, sessions.create("ADMIN", admin.id().toString(), 0, 8 * 3600));
        });
        if (result == null) throw unauthorized();
        attempts.invalidate("account:" + TokenSessionStore.hash(normalized));
        return result;
    }

    private void ensureCodeRow(String email) {
        try {
            transactions.executeWithoutResult(status -> {
                if (!codes.existsByEmail(email)) codes.insertPlaceholder(email);
            });
        } catch (DuplicateKeyException ignored) {
            // A concurrent request created the row. Lock it in the next transaction.
        }
    }

    private boolean disabled(String email) { return accounts.existsDisabledByEmail(email); }
    private static String normalize(String email) { return email.trim().toLowerCase(Locale.ROOT); }

    public Login refresh(String token) {
        var issued = sessions.rotate(token, "ADMIN", session -> find(UUID.fromString(session.subject())) != null);
        Admin admin = find(UUID.fromString(issued.session().subject()));
        if (admin == null) { sessions.revoke(issued.session().id()); throw unauthorized(); }
        return response(admin, issued);
    }

    public void logout(String token) { sessions.logout(token, "ADMIN"); }

    public Admin authenticate(String token) {
        var principal = jwt.getAdminPrincipal(token).orElseThrow(AdminAuthService::unauthorized);
        if (!sessions.active(principal.sessionId(), "ADMIN", principal.adminId().toString(), 0)) throw unauthorized();
        Admin admin = find(principal.adminId());
        if (admin == null) throw unauthorized();
        return admin;
    }

    private Admin find(UUID id) {
        return accounts.findEnabledById(id).filter(account -> allowedEmails.contains(normalize(account.email())))
                .map(account -> new Admin(account.id(), account.email())).orElse(null);
    }

    private Login response(Admin admin, TokenSessionStore.Issued issued) {
        long seconds = Math.min(900, Duration.between(java.time.Instant.now(), issued.session().expiresAt()).toSeconds());
        return new Login(admin, jwt.createAdminToken(admin.id(), issued.session().id(), seconds),
                issued.refreshToken(), seconds, issued.session().expiresAt());
    }

    private void rateLimit(String key, int maximum) {
        if (attempts.get(key, ignored -> new AtomicInteger()).incrementAndGet() > maximum)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "잠시 후 다시 로그인해주세요.");
    }
    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "관리자 인증에 실패했습니다.");
    }
}
