package com.biolog.biologserver.admin.service;

import com.biolog.biologserver.accountdeletion.repository.AccountDeletionRequestRepository;
import com.biolog.biologserver.accountdeletion.service.UserDeletionService;
import com.biolog.biologserver.admin.repository.AdminUserRepository;
import com.biolog.biologserver.admin.repository.UserSanctionRepository;
import com.biolog.biologserver.auth.common.service.TokenSessionStore;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class AdminUserService {
    private final AdminUserRepository users;
    private final UserSanctionRepository sanctions;
    private final AccountDeletionRequestRepository deletionRequests;
    private final TokenSessionStore sessions;
    private final UserDeletionService deletion;
    public AdminUserService(AdminUserRepository users, UserSanctionRepository sanctions,
            AccountDeletionRequestRepository deletionRequests, TokenSessionStore sessions, UserDeletionService deletion) {
        this.users = users; this.sanctions = sanctions; this.deletionRequests = deletionRequests; this.sessions = sessions; this.deletion = deletion;
    }
    public record UserDetail(Integer id, String nickname, boolean blocked, boolean deleted, String deletionStatus, Instant blockedUntil) {}
    public record UserPage(List<UserDetail> items, boolean hasNext) {}
    public record Sanction(UUID id, String actor, String action, String reason, Instant createdAt, Instant blockedUntil) {}
    public record DeletionResult(UUID requestId, String status) {}

    public UserPage list(String search, int page, int size) {
        requirePage(page, size);
        String term = search == null ? "" : search.trim();
        var items = users.search(term, size + 1, (long) page * size);
        return new UserPage(items.stream().limit(size)
                .map(user -> new UserDetail(user.id(), user.nickname(), user.blocked(), user.deleted(), null, user.blockedUntil())).toList(), items.size() > size);
    }

    public UserDetail find(int userId) {
        var row = users.findById(userId);
        String state = sanctions.findLatestDeletionStatus(userId).orElse(null);
        if (row.isEmpty()) {
            if (state != null) return new UserDetail(userId, null, false, true, state, null);
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "사용자를 찾을 수 없습니다.");
        }
        var user = row.get();
        return new UserDetail(user.id(), user.nickname(), user.blocked(), user.deleted(), state, user.blockedUntil());
    }

    @Transactional
    public UserDetail block(int userId, boolean blocked, String actor, String reason) {
        return block(userId, blocked, actor, reason, null);
    }

    @Transactional
    public UserDetail block(int userId, boolean blocked, String actor, String reason, Integer days) {
        if (days != null && (days < 1 || days > 36500))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "차단 일수는 1 이상 36500 이하의 정수여야 합니다.");
        if (blocked && (reason == null || reason.isBlank() || reason.trim().length() > 500))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "차단 사유를 500자 이내로 입력해주세요.");
        boolean current = users.findActiveBlockedStateForUpdate(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "사용자를 찾을 수 없습니다."));
        if (current != blocked || (blocked && days != null)) {
            Instant now = Instant.now();
            Instant blockedUntil = blocked && days != null ? now.plus(days, java.time.temporal.ChronoUnit.DAYS) : null;
            users.updateBlockedAndInvalidateCredentials(userId, blocked, blockedUntil);
            sessions.revokeAll("USER", Integer.toString(userId));
            sanctions.insert(UUID.randomUUID(), userId, actor, blocked ? "BLOCK" : "UNBLOCK",
                    blocked ? reason.trim() : "관리자 수동 해제", null, now, blockedUntil);
        }
        return find(userId);
    }

    public List<Sanction> sanctions(int userId) {
        return sanctions.findAllByUserId(userId).stream()
                .map(row -> new Sanction(row.id(), row.actor(), row.action(), row.reason(), row.createdAt(), row.blockedUntil())).toList();
    }

    public DeletionResult delete(int userId, String nickname, String actor, String reason) {
        UUID id = deletion.requestAdminDeletion(userId, nickname, actor, reason);
        return new DeletionResult(id, deletionRequests.findById(id).orElseThrow().getStatus().name());
    }

    private static void requirePage(int page, int size) {
        if (page < 0 || page > 1000000 || size < 1 || size > 100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "페이지 범위가 올바르지 않습니다.");
    }
}
