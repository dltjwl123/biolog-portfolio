package com.biolog.biologserver.auth.common.service;

import com.biolog.biologserver.admin.service.AdminAuthService;
import com.biolog.biologserver.admin.service.AdminUserService;
import com.biolog.biologserver.admin.config.AdminSecurityFilter;
import com.biolog.biologserver.accountdeletion.service.UserObjectStorageCleaner;
import com.biolog.biologserver.auth.common.dto.AuthResponse;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;
import com.biolog.biologserver.user.service.UserPasswordService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.CountDownLatch;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "app.admin.allowed-emails=admin@example.com,second@example.com")
class SessionAdministrationIntegrationTests {
    @Autowired AuthSessionService auth;
    @Autowired JwtService jwt;
    @Autowired TokenSessionStore sessions;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwords;
    @Autowired UserPasswordService passwordService;
    @Autowired AdminAuthService adminAuth;
    @Autowired com.biolog.biologserver.admin.repository.AdminAccountRepository adminAccounts;
    @Autowired com.biolog.biologserver.admin.repository.AdminLoginCodeRepository adminCodes;
    @Autowired AdminUserService adminUsers;
    @Autowired AdminSecurityFilter security;
    @Autowired JdbcTemplate jdbc;
    @Autowired com.biolog.biologserver.accountdeletion.service.UserDeletionService deletion;
    @MockitoBean UserObjectStorageCleaner storage;
    @MockitoBean com.biolog.biologserver.admin.service.AdminLoginMailService mail;
    @Autowired org.springframework.transaction.PlatformTransactionManager manager;

    @AfterEach void cleanup() {
        jdbc.update("delete from auth_sessions");
        jdbc.update("delete from admin_login_codes");
        jdbc.update("delete from admin_accounts");
        jdbc.update("delete from user_sanctions");
        users.deleteAll();
    }

    private User user() {
        String name = UUID.randomUUID().toString().substring(0, 10);
        return users.saveAndFlush(User.emailUser(name + "@example.com", passwords.encode("original-password"), name));
    }
    private AdminAuthService.Login admin() {
        String code = requestCode("admin@example.com");
        return adminAuth.login("admin@example.com", code, UUID.randomUUID().toString());
    }

    private String requestCode(String email) {
        org.mockito.Mockito.clearInvocations(mail);
        adminAuth.requestCode(email, UUID.randomUUID().toString());
        var code = org.mockito.ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.verify(mail).sendCode(org.mockito.ArgumentMatchers.eq(email), code.capture());
        return code.getValue();
    }

    @Test void administratorCodeIsHashedSingleUseAndRetainsIdentityAcrossLogins() {
        String code = requestCode("admin@example.com");
        String hash = jdbc.queryForObject("select code_hash from admin_login_codes", String.class);
        assertNotEquals(code, hash);
        assertTrue(passwords.matches(code, hash));
        var first = adminAuth.login("ADMIN@example.com", code, UUID.randomUUID().toString());
        assertThrows(ResponseStatusException.class, () -> adminAuth.login("admin@example.com", code, "replay"));
        jdbc.update("update admin_login_codes set sent_at = ?", Timestamp.from(Instant.EPOCH));
        var second = adminAuth.login("admin@example.com", requestCode("admin@example.com"), "next");
        assertEquals(first.admin().id(), second.admin().id());
    }

    @Test void administratorCodeLimitsFailuresExpiryResendAndUnregisteredAddresses() {
        String code = requestCode("admin@example.com");
        org.mockito.Mockito.clearInvocations(mail);
        adminAuth.requestCode("admin@example.com", "resend");
        adminAuth.requestCode("outsider@example.com", "outsider");
        org.mockito.Mockito.verifyNoInteractions(mail);
        String wrong = code.equals("000000") ? "111111" : "000000";
        for (int i = 0; i < 5; i++)
            assertThrows(ResponseStatusException.class, () -> adminAuth.login("admin@example.com", wrong, "wrong"));
        assertEquals(5, jdbc.queryForObject("select attempts from admin_login_codes", Integer.class));
        assertThrows(ResponseStatusException.class, () -> adminAuth.login("admin@example.com", code, "locked"));
        String second = requestCode("second@example.com");
        jdbc.update("update admin_login_codes set expires_at = ?", Timestamp.from(Instant.EPOCH));
        assertThrows(ResponseStatusException.class, () -> adminAuth.login("second@example.com", second, "expired"));
        assertEquals(0, jdbc.queryForObject("select count(*) from admin_accounts", Integer.class));
    }

    @Test void removedOrDisabledAdministratorCannotUseExistingSessions() {
        var login = admin();
        var removed = new AdminAuthService(adminAccounts, adminCodes, passwords, sessions, jwt, manager, mail, "second@example.com");
        assertThrows(ResponseStatusException.class, () -> removed.authenticate(login.accessToken()));
        assertThrows(ResponseStatusException.class, () -> removed.refresh(login.refreshToken()));
        removed.revokeExcludedAdministrators();
        assertThrows(ResponseStatusException.class, () -> adminAuth.authenticate(login.accessToken()));
        jdbc.update("update admin_accounts set enabled = false");
        assertThrows(ResponseStatusException.class, () -> adminAuth.authenticate(login.accessToken()));
        org.mockito.Mockito.clearInvocations(mail);
        jdbc.update("update admin_login_codes set sent_at = ?", Timestamp.from(Instant.EPOCH));
        adminAuth.requestCode("admin@example.com", "disabled");
        org.mockito.Mockito.verifyNoInteractions(mail);
    }

    @Test void simultaneousCodeRequestsSendOnlyOneCodeAcrossDatabaseTransactions() throws Exception {
        CountDownLatch ready = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Runnable request = () -> {
                try { ready.await(); } catch (InterruptedException interrupted) { throw new IllegalStateException(interrupted); }
                adminAuth.requestCode("second@example.com", UUID.randomUUID().toString());
            };
            var first = executor.submit(request);
            var second = executor.submit(request);
            ready.countDown();
            first.get(); second.get();
            org.mockito.Mockito.verify(mail, org.mockito.Mockito.times(1)).sendCode(
                    org.mockito.ArgumentMatchers.eq("second@example.com"), org.mockito.ArgumentMatchers.anyString());
            assertEquals(1, jdbc.queryForObject("select count(*) from admin_login_codes", Integer.class));
        }
    }

    @Test void concurrentCodeUseIssuesOnlyOneAdministratorSession() throws Exception {
        String code = requestCode("second@example.com");
        CountDownLatch ready = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Boolean> login = () -> {
                ready.await();
                try { adminAuth.login("second@example.com", code, UUID.randomUUID().toString()); return true; }
                catch (ResponseStatusException expected) { return false; }
            };
            var first = executor.submit(login);
            var second = executor.submit(login);
            ready.countDown();
            assertNotEquals(first.get(), second.get());
            assertEquals(1, jdbc.queryForObject("select count(*) from auth_sessions where kind = 'ADMIN'", Integer.class));
        }
    }

    @Test void rotatesWithoutExtendingExpiryAndCommitsReplayRevocation() {
        AuthResponse original = auth.createSession(user());
        assertEquals(900, original.expiresInSeconds());
        assertNotNull(jwt.getAccessTokenPrincipal(original.accessToken()).orElseThrow().sessionId());
        String hash = jdbc.queryForObject("select token_hash from auth_refresh_tokens", String.class);
        assertNotEquals(original.refreshToken(), hash);
        assertEquals(TokenSessionStore.hash(original.refreshToken()), hash);
        AuthResponse rotated = auth.refresh(original.refreshToken());
        assertNotEquals(original.refreshToken(), rotated.refreshToken());
        assertEquals(original.refreshExpiresAt(), rotated.refreshExpiresAt());
        assertEquals(original.user().id(), auth.currentUser(rotated.accessToken()).id());
        assertThrows(ResponseStatusException.class, () -> auth.refresh(original.refreshToken()));
        assertThrows(ResponseStatusException.class, () -> auth.currentUser(rotated.accessToken()));
        assertThrows(ResponseStatusException.class, () -> auth.refresh(rotated.refreshToken()));
    }

    @Test void logoutRevokesOnlyOneDeviceAndExpiredSessionCannotRefresh() {
        User user = user();
        AuthResponse first = auth.createSession(user);
        AuthResponse second = auth.createSession(user);
        auth.logout(first.refreshToken());
        assertThrows(ResponseStatusException.class, () -> auth.currentUser(first.accessToken()));
        assertEquals(user.getId(), auth.currentUser(second.accessToken()).id());
        jdbc.update("update auth_sessions set expires_at = ?", Timestamp.from(Instant.now().minusSeconds(1)));
        assertThrows(ResponseStatusException.class, () -> auth.refresh(second.refreshToken()));
    }

    @Test void passwordChangeAndBlockInvalidateAllCredentialsAndUnblockRequiresNewLogin() {
        User user = user();
        AuthResponse first = auth.createSession(user);
        passwordService.changePassword(user.getId(), "original-password", "changed-password");
        assertThrows(ResponseStatusException.class, () -> auth.refresh(first.refreshToken()));
        assertThrows(ResponseStatusException.class, () -> auth.currentUser(first.accessToken()));
        user = users.findById(user.getId()).orElseThrow();
        AuthResponse second = auth.createSession(user);
        Integer id = user.getId();
        adminUsers.block(id, true, "admin:test", "반복 신고");
        assertThrows(ResponseStatusException.class, () -> auth.currentUser(second.accessToken()));
        assertThrows(ResponseStatusException.class, () -> auth.refresh(second.refreshToken()));
        assertThrows(ResponseStatusException.class, () -> auth.createSession(users.findById(id).orElseThrow()));
        adminUsers.block(id, true, "admin:test", "중복 요청");
        assertEquals(1, adminUsers.sanctions(id).size());
        adminUsers.block(id, false, "admin:test", "검토 후 해제");
        assertThrows(ResponseStatusException.class, () -> auth.currentUser(second.accessToken()));
        assertNotNull(auth.createSession(users.findById(id).orElseThrow()).refreshToken());
    }

    @Test void timedBlockExpiresWithoutRestoringRevokedSessionsAndCanBeAppliedAgain() {
        User user = user();
        Integer id = user.getId();
        AuthResponse original = auth.createSession(user);
        Instant before = Instant.now();
        var blocked = adminUsers.block(id, true, "admin:test", "반복 위반", 7);
        assertTrue(blocked.blocked());
        assertFalse(blocked.blockedUntil().isBefore(before.plusSeconds(7 * 86400L)));
        assertEquals(blocked.blockedUntil(), adminUsers.sanctions(id).getFirst().blockedUntil());
        assertThrows(ResponseStatusException.class, () -> auth.createSession(users.findById(id).orElseThrow()));
        jdbc.update("update users set blocked_until = ? where id = ?", Timestamp.from(Instant.now().minusSeconds(1)), id);
        assertFalse(users.findById(id).orElseThrow().isBlocked());
        assertFalse(adminUsers.find(id).blocked());
        assertNull(adminUsers.find(id).blockedUntil());
        assertFalse(adminUsers.list(user.getNickname(), 0, 30).items().getFirst().blocked());
        assertThrows(ResponseStatusException.class, () -> auth.currentUser(original.accessToken()));
        assertThrows(ResponseStatusException.class, () -> auth.refresh(original.refreshToken()));
        assertNotNull(auth.createSession(users.findById(id).orElseThrow()));
        assertTrue(adminUsers.block(id, true, "admin:test", "재차 위반", 1).blocked());
        assertFalse(adminUsers.block(id, false, "admin:test", null).blocked());
        assertNull(jdbc.queryForObject("select blocked_until from users where id = ?", Timestamp.class, id));
        assertEquals("관리자 수동 해제", adminUsers.sanctions(id).getFirst().reason());
        assertNotNull(auth.createSession(users.findById(id).orElseThrow()));
    }

    @Test void invalidBlockDaysAreRejectedWithoutChangingUserOrHistory() {
        Integer id = user().getId();
        for (int days : new int[] {0, -1, 36501})
            assertThrows(ResponseStatusException.class, () -> adminUsers.block(id, true, "admin:test", "위반", days));
        assertFalse(adminUsers.find(id).blocked());
        assertTrue(adminUsers.sanctions(id).isEmpty());
    }

    @Test void concurrentRefreshAllowsOnlyOneRotationAndRevokesReplayedFamily() throws Exception {
        AuthResponse response = auth.createSession(user());
        CountDownLatch ready = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Boolean> rotate = () -> {
                ready.await();
                try { auth.refresh(response.refreshToken()); return true; }
                catch (ResponseStatusException expected) { return false; }
            };
            var first = executor.submit(rotate);
            var second = executor.submit(rotate);
            ready.countDown();
            assertNotEquals(first.get(), second.get());
            assertThrows(ResponseStatusException.class, () -> auth.currentUser(response.accessToken()));
        }
    }

    @Test void adminSessionsAreSeparateAndCannotExtendPastEightHours() {
        var login = admin();
        assertTrue(login.expiresAt().isBefore(Instant.now().plusSeconds(8 * 3600 + 1)));
        assertTrue(jwt.getAccessTokenPrincipal(login.accessToken()).isEmpty());
        AuthResponse user = auth.createSession(user());
        assertThrows(ResponseStatusException.class, () -> adminAuth.authenticate(user.accessToken()));
        assertThrows(ResponseStatusException.class, () -> auth.refresh(login.refreshToken()));
        var rotated = adminAuth.refresh(login.refreshToken());
        assertEquals(login.expiresAt(), rotated.expiresAt());
        assertEquals(login.admin().id(), adminAuth.authenticate(rotated.accessToken()).id());
        assertThrows(ResponseStatusException.class, () -> adminAuth.refresh(login.refreshToken()));
        assertThrows(ResponseStatusException.class, () -> adminAuth.authenticate(rotated.accessToken()));
    }

    @Test void cookieAuthenticationRequiresTrustedOriginAndCsrfHeaderForMutations() throws Exception {
        var login = admin();
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/admin/users/1/block");
        request.setCookies(new jakarta.servlet.http.Cookie("biolog_admin_access", login.accessToken()));
        request.addHeader("Origin", "https://evil.example");
        request.addHeader("X-Admin-Request", "true");
        MockHttpServletResponse response = new MockHttpServletResponse();
        security.doFilter(request, response, (req, res) -> fail("Untrusted origin reached controller"));
        assertEquals(403, response.getStatus());
        request = new MockHttpServletRequest("POST", "/api/admin/users/1/block");
        request.setCookies(new jakarta.servlet.http.Cookie("biolog_admin_access", login.accessToken()));
        request.addHeader("Origin", "https://example.org");
        response = new MockHttpServletResponse();
        security.doFilter(request, response, (req, res) -> fail("Missing CSRF header reached controller"));
        assertEquals(403, response.getStatus());
        request.addHeader("X-Admin-Request", "true");
        response = new MockHttpServletResponse();
        security.doFilter(request, response, (req, res) -> assertNotNull(req.getAttribute(AdminSecurityFilter.ADMIN_ATTRIBUTE)));
        assertEquals("no-store", response.getHeader("Cache-Control"));
    }

    @Test void forcedDeletionUsesExistingCleanupAndAnonymizesReason() {
        User user = user();
        AuthResponse session = auth.createSession(user);
        Integer id = user.getId();
        assertThrows(ResponseStatusException.class, () -> adminUsers.delete(id, "다른 닉네임", "admin:test", "신고 확인"));
        var result = adminUsers.delete(id, user.getNickname(), "admin:test", "신고 확인");
        assertEquals("COMPLETED", result.status());
        assertTrue(users.findById(id).isEmpty());
        assertTrue(adminUsers.find(id).deleted());
        assertEquals("COMPLETED", adminUsers.find(id).deletionStatus());
        assertNull(adminUsers.sanctions(id).getFirst().reason());
        assertThrows(ResponseStatusException.class, () -> auth.refresh(session.refreshToken()));
    }

    @Test void staleProfileMutationCannotUndoAnAdministratorBlock() {
        User stale = user();
        adminUsers.block(stale.getId(), true, "admin:test", "신고 확인");
        stale.updateProfile("이전 화면에서 수정", null);
        assertThrows(org.springframework.dao.OptimisticLockingFailureException.class, () -> users.saveAndFlush(stale));
        assertTrue(users.findById(stale.getId()).orElseThrow().isBlocked());
    }

    @Test void failedStorageCleanupKeepsAccessDisabledAndRetriesExistingDeletionRequest() {
        User user = user();
        AuthResponse session = auth.createSession(user);
        org.mockito.Mockito.doThrow(new IllegalStateException("Synthetic storage failure")).doNothing()
                .when(storage).deleteAllForUser(org.mockito.ArgumentMatchers.eq(user.getId()),
                        org.mockito.ArgumentMatchers.any(UUID.class), org.mockito.ArgumentMatchers.anyInt());
        var result = adminUsers.delete(user.getId(), user.getNickname(), "admin:test", "삭제 요청");
        assertEquals("PENDING", result.status());
        assertTrue(adminUsers.find(user.getId()).deleted());
        assertThrows(ResponseStatusException.class, () -> auth.currentUser(session.accessToken()));
        assertThrows(ResponseStatusException.class, () -> auth.refresh(session.refreshToken()));
        deletion.retryPendingRequests();
        assertEquals("COMPLETED", adminUsers.find(user.getId()).deletionStatus());
    }
}
