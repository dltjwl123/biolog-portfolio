package com.biolog.biologserver.admin.config;

import com.biolog.biologserver.admin.service.AdminAuthService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.server.ResponseStatusException;
import java.io.IOException;
import java.util.Arrays;
import java.util.Set;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class AdminSecurityFilter extends OncePerRequestFilter {
    public static final String ADMIN_ATTRIBUTE = "biolog.admin";
    private final AdminAuthService auth;
    private final Set<String> origins;
    public AdminSecurityFilter(AdminAuthService auth,
            @Value("${app.admin.allowed-origins:http://127.0.0.1:4173}") String allowedOrigins) {
        this.auth = auth;
        origins = Set.copyOf(Arrays.stream(allowedOrigins.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList());
    }

    @Override protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/admin/")
                && !request.getRequestURI().startsWith("/api/internal/moderation");
    }

    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws IOException, ServletException {
        response.setHeader("Cache-Control", "no-store");
        String path = request.getRequestURI();
        String origin = request.getHeader("Origin");
        if (origin != null && !origins.contains(origin)) { response.sendError(403); return; }
        if (origin != null) {
            response.setHeader("Access-Control-Allow-Origin", origin);
            response.setHeader("Access-Control-Allow-Credentials", "true");
            response.setHeader("Vary", "Origin");
        }
        if (request.getMethod().equals("OPTIONS")) {
            if (origin == null) { response.sendError(403); return; }
            response.setHeader("Access-Control-Allow-Methods", "GET,POST,OPTIONS");
            response.setHeader("Access-Control-Allow-Headers", "Content-Type,X-Admin-Request");
            response.setStatus(204); return;
        }
        if (!request.getMethod().equals("GET") && (!origins.contains(origin == null ? "" : origin)
                || !"true".equals(request.getHeader("X-Admin-Request")))) {
            response.sendError(403); return;
        }
        if (Set.of("/api/admin/auth/code", "/api/admin/auth/login", "/api/admin/auth/refresh", "/api/admin/auth/logout").contains(path)) {
            chain.doFilter(request, response); return;
        }
        String token = cookie(request, "biolog_admin_access");
        if (token == null) { response.sendError(401); return; }
        try {
            request.setAttribute(ADMIN_ATTRIBUTE, auth.authenticate(token));
        } catch (ResponseStatusException exception) {
            response.sendError(exception.getStatusCode().value()); return;
        }
        chain.doFilter(request, response);
    }

    public static String cookie(HttpServletRequest request, String name) {
        if (request.getCookies() == null) return null;
        return Arrays.stream(request.getCookies()).filter(cookie -> name.equals(cookie.getName()))
                .map(jakarta.servlet.http.Cookie::getValue).findFirst().orElse(null);
    }

    public static AdminAuthService.Admin requireAdmin(HttpServletRequest request) {
        if (request.getAttribute(ADMIN_ATTRIBUTE) instanceof AdminAuthService.Admin admin) return admin;
        throw new ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED);
    }
}
