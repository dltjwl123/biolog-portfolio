package com.biolog.biologserver.admin.config;

import com.biolog.biologserver.admin.service.AdminAuthService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminSecurityFilterTests {
    private final AdminAuthService authentication = mock(AdminAuthService.class);
    private final AdminSecurityFilter filter = new AdminSecurityFilter(authentication, "https://example.org");

    @Test void authorizationHeaderAloneCannotReadOrChangeManagementData() throws Exception {
        for (String path : new String[]{"/api/internal/moderation/cases", "/api/internal/moderation/profile-cases", "/api/admin/users"}) {
            for (String method : new String[]{"GET", "POST"}) {
                var request = request(method, path);
                request.addHeader("Authorization", "Bearer obsolete-credential");
                var response = new MockHttpServletResponse();
                filter.doFilter(request, response, (req, res) -> fail("Header-only authentication reached controller"));
                assertEquals(401, response.getStatus());
                assertEquals("no-store", response.getHeader("Cache-Control"));
            }
        }
        verifyNoInteractions(authentication);
    }

    @Test void authenticatedCookieIdentifiesTheAdministratorForBothReportTypes() throws Exception {
        var administrator = new AdminAuthService.Admin(UUID.randomUUID(), "admin@example.com");
        when(authentication.authenticate("administrator-cookie")).thenReturn(administrator);
        for (String path : new String[]{"/api/internal/moderation/cases", "/api/internal/moderation/profile-cases", "/api/admin/users"}) {
            var request = request("GET", path);
            request.setCookies(new Cookie("biolog_admin_access", "administrator-cookie"));
            var response = new MockHttpServletResponse();
            filter.doFilter(request, response, (req, res) -> assertEquals(administrator, req.getAttribute(AdminSecurityFilter.ADMIN_ATTRIBUTE)));
            assertEquals(200, response.getStatus());
        }
    }

    @Test void authorizationHeaderDoesNotBypassOriginOrCsrfChecks() throws Exception {
        for (String path : new String[]{"/api/internal/moderation/cases/id/hide", "/api/internal/moderation/profile-cases/id/confirm", "/api/admin/users/1/block"}) {
            var request = request("POST", path);
            request.addHeader("Authorization", "Bearer obsolete-credential");
            request.setCookies(new Cookie("biolog_admin_access", "administrator-cookie"));
            request.removeHeader("X-Admin-Request");
            var response = new MockHttpServletResponse();
            filter.doFilter(request, response, (req, res) -> fail("Missing CSRF header reached controller"));
            assertEquals(403, response.getStatus());
            request.addHeader("X-Admin-Request", "true");
            request.removeHeader("Origin");
            request.addHeader("Origin", "https://untrusted.example");
            response = new MockHttpServletResponse();
            filter.doFilter(request, response, (req, res) -> fail("Untrusted origin reached controller"));
            assertEquals(403, response.getStatus());
        }
        verifyNoInteractions(authentication);
    }

    @Test void expiredOrUserCookieCannotAccessModerationEvenWithAuthorizationHeader() throws Exception {
        when(authentication.authenticate("invalid-cookie")).thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var request = request("GET", "/api/internal/moderation/cases");
        request.setCookies(new Cookie("biolog_admin_access", "invalid-cookie"));
        request.addHeader("Authorization", "Bearer obsolete-credential");
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> fail("Invalid administrator cookie reached controller"));
        assertEquals(401, response.getStatus());
    }

    @Test void trustedPreflightSucceedsWithoutAuthentication() throws Exception {
        var request = request("OPTIONS", "/api/internal/moderation/cases");
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> fail("Preflight reached controller"));
        assertEquals(204, response.getStatus());
        assertEquals("https://example.org", response.getHeader("Access-Control-Allow-Origin"));
        assertEquals("true", response.getHeader("Access-Control-Allow-Credentials"));
        verifyNoInteractions(authentication);
    }

    private static MockHttpServletRequest request(String method, String path) {
        var request = new MockHttpServletRequest(method, path);
        request.addHeader("Origin", "https://example.org");
        request.addHeader("X-Admin-Request", "true");
        return request;
    }
}
