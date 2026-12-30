package com.biolog.biologserver.auth.common.controller;

import com.biolog.biologserver.auth.common.dto.UserResponse;
import com.biolog.biologserver.auth.common.service.AuthSessionService;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    public record RefreshRequest(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 128) String refreshToken) {}

    @org.springframework.web.bind.annotation.PostMapping("/refresh")
    public com.biolog.biologserver.auth.common.dto.AuthResponse refresh(
            @jakarta.validation.Valid @org.springframework.web.bind.annotation.RequestBody RefreshRequest request) {
        return authSessionService.refresh(request.refreshToken());
    }

    @org.springframework.web.bind.annotation.PostMapping("/logout")
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@jakarta.validation.Valid @org.springframework.web.bind.annotation.RequestBody RefreshRequest request) {
        authSessionService.logout(request.refreshToken());
    }

    private static final String BEARER_PREFIX = "Bearer ";

    private final AuthSessionService authSessionService;

    public AuthController(AuthSessionService authSessionService) {
        this.authSessionService = authSessionService;
    }

    @GetMapping("/me")
    public UserResponse currentUser(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        if (!authorization.startsWith(BEARER_PREFIX)
                || authorization.length() <= BEARER_PREFIX.length()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Bearer 토큰이 필요합니다.");
        }
        return authSessionService.currentUser(authorization.substring(BEARER_PREFIX.length()));
    }
}
