package com.biolog.biologserver.auth.common.service;

import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthenticatedUserService {
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final TokenSessionStore sessions;

    public AuthenticatedUserService(JwtService jwtService, UserRepository userRepository, TokenSessionStore sessions) {
        this.sessions = sessions;
        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    public User requireUser(String authorization) {
        if (authorization == null || !authorization.startsWith(BEARER_PREFIX)) {
            throw unauthorized();
        }
        JwtService.AccessTokenPrincipal principal = jwtService
                .getAccessTokenPrincipal(authorization.substring(BEARER_PREFIX.length()))
                .orElseThrow(this::unauthorized);
        User user = userRepository.findByIdAndDeletedAtIsNull(principal.userId())
                .orElseThrow(this::unauthorized);
        if (user.isBlocked() || principal.credentialVersion() != user.getCredentialVersion()
                || !sessions.active(principal.sessionId(), "USER",
                    user.getId().toString(), user.getCredentialVersion())) {
            throw unauthorized();
        }
        return user;
    }

    public User findUserIfPresent(String authorization) {
        if (authorization == null) {
            return null;
        }
        return requireUser(authorization);
    }

    private ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "유효하지 않거나 만료된 토큰입니다.");
    }
}
