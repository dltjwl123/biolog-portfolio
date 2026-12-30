package com.biolog.biologserver.admin.controller;

import com.biolog.biologserver.admin.service.AdminAuthService;
import com.biolog.biologserver.admin.config.AdminSecurityFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.time.Duration;
import java.time.Instant;

@RestController
@RequestMapping("/api/admin/auth")
public class AdminAuthController {
    private final AdminAuthService auth;
    private final boolean secure;
    public AdminAuthController(AdminAuthService auth, @Value("${app.admin.cookie-secure:true}") boolean secure) {
        this.auth = auth; this.secure = secure;
    }
    public record LoginRequest(@NotBlank @Email @Size(max=254) String email, @NotBlank @Pattern(regexp="[0-9]{6}") String code) {}
    public record Response(AdminAuthService.Admin admin, long expiresInSeconds, Instant refreshExpiresAt) {}

    public record CodeRequest(@NotBlank @Email @Size(max=254) String email) {}
    @PostMapping("/code")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void code(@Valid @RequestBody CodeRequest body, HttpServletRequest request) {
        auth.requestCode(body.email(), request.getRemoteAddr());
    }
    @PostMapping("/login")
    public Response login(@Valid @RequestBody LoginRequest body, HttpServletRequest request, HttpServletResponse response) {
        return writeCookies(auth.login(body.email(), body.code(), request.getRemoteAddr()), response);
    }
    @PostMapping("/refresh")
    public Response refresh(HttpServletRequest request, HttpServletResponse response) {
        String token = AdminSecurityFilter.cookie(request, "biolog_admin_refresh");
        if (token == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return writeCookies(auth.refresh(token), response);
    }
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        String token = AdminSecurityFilter.cookie(request, "biolog_admin_refresh");
        if (token != null) auth.logout(token);
        cookie(response, "biolog_admin_access", "", "/", 0);
        cookie(response, "biolog_admin_refresh", "", "/api/admin/auth", 0);
    }
    @GetMapping("/me")
    public AdminAuthService.Admin me(HttpServletRequest request) { return AdminSecurityFilter.requireAdmin(request); }

    private Response writeCookies(AdminAuthService.Login login, HttpServletResponse response) {
        cookie(response, "biolog_admin_access", login.accessToken(), "/", login.seconds());
        cookie(response, "biolog_admin_refresh", login.refreshToken(), "/api/admin/auth",
                Math.max(0, Duration.between(Instant.now(), login.expiresAt()).toSeconds()));
        return new Response(login.admin(), login.seconds(), login.expiresAt());
    }
    private void cookie(HttpServletResponse response, String name, String value, String path, long seconds) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(name, value).httpOnly(true).secure(secure)
                .sameSite("Strict").path(path).maxAge(seconds).build().toString());
    }
}
