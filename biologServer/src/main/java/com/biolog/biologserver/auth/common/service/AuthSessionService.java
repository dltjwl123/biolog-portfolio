package com.biolog.biologserver.auth.common.service;

import com.biolog.biologserver.auth.common.dto.AuthResponse;
import com.biolog.biologserver.auth.common.dto.UserResponse;
import com.biolog.biologserver.storage.service.ProfilePhotoStorage;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthSessionService {

    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final ProfilePhotoStorage profilePhotoStorage;
    private final TokenSessionStore sessions;
    private final AuthenticatedUserService authenticatedUsers;
    private static final long ACCESS_SECONDS = 900;

    public AuthSessionService(
            UserRepository userRepository,
            JwtService jwtService,
            ProfilePhotoStorage profilePhotoStorage,
            TokenSessionStore sessions, AuthenticatedUserService authenticatedUsers
    ) {
        this.userRepository = userRepository;
        this.jwtService = jwtService;
        this.profilePhotoStorage = profilePhotoStorage;
        this.sessions = sessions;
        this.authenticatedUsers = authenticatedUsers;
    }

    @Transactional
    public AuthResponse createSession(User user) {
        if (user.isBlocked() || user.getDeletedAt() != null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "이용이 제한된 계정입니다.");
        }
        return response(user, sessions.create("USER", user.getId().toString(), user.getCredentialVersion(), 30 * 86400L));
    }

    public AuthResponse refresh(String refreshToken) {
        TokenSessionStore.Issued issued = sessions.rotate(refreshToken, "USER", session ->
                userRepository.findByIdAndDeletedAtIsNull(Integer.valueOf(session.subject()))
                        .filter(user -> !user.isBlocked() && user.getCredentialVersion() == session.version()).isPresent());
        User user = userRepository.findByIdAndDeletedAtIsNull(Integer.valueOf(issued.session().subject()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (user.isBlocked() || user.getCredentialVersion() != issued.session().version()) {
            sessions.revoke(issued.session().id());
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return response(user, issued);
    }

    public void logout(String refreshToken) { sessions.logout(refreshToken, "USER"); }

    private AuthResponse response(User user, TokenSessionStore.Issued issued) {
        long lifetime = Math.min(ACCESS_SECONDS, java.time.Duration.between(java.time.Instant.now(), issued.session().expiresAt()).toSeconds());
        return new AuthResponse(jwtService.createToken(user, issued.session().id(), lifetime), "Bearer", toResponse(user),
                issued.refreshToken(), lifetime, issued.session().expiresAt());
    }

    @Transactional(readOnly = true)
    public UserResponse currentUser(String token) {
        User user = authenticatedUsers.requireUser("Bearer " + token);
        return toResponse(user);
    }

    private UserResponse toResponse(User user) {
        String profilePhotoUrl = user.getProfilePhotoPath() == null
                ? null
                : profilePhotoStorage.createSavedImageReadUrl(user.getProfilePhotoPath()).toString();
        return UserResponse.from(user, profilePhotoUrl);
    }
}
