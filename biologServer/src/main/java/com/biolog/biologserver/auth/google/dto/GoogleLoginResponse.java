package com.biolog.biologserver.auth.google.dto;

import com.biolog.biologserver.auth.common.dto.AuthResponse;

import com.biolog.biologserver.auth.common.dto.UserResponse;


public record GoogleLoginResponse(
        boolean registrationRequired,
        String registrationToken,
        String accessToken,
        String tokenType,
        UserResponse user,
        String refreshToken, long expiresInSeconds, java.time.Instant refreshExpiresAt
) {

    public static GoogleLoginResponse registrationRequired(String registrationToken) {
        return new GoogleLoginResponse(true, registrationToken, null, null, null, null, 0, null);
    }

    public static GoogleLoginResponse authenticated(AuthResponse response) {
        return new GoogleLoginResponse(
                false,
                null,
                response.accessToken(),
                response.tokenType(),
                response.user(), response.refreshToken(), response.expiresInSeconds(), response.refreshExpiresAt()
        );
    }
}
