package com.biolog.biologserver.auth.apple.dto;

import com.biolog.biologserver.auth.common.dto.AuthResponse;

import com.biolog.biologserver.auth.common.dto.UserResponse;

import java.time.Instant;

public record AppleLoginResponse(
        boolean registrationRequired,
        String registrationToken,
        String accessToken,
        String tokenType,
        UserResponse user,
        String refreshToken,
        long expiresInSeconds,
        Instant refreshExpiresAt
) {

    public static AppleLoginResponse registrationRequired(String registrationToken) {
        return new AppleLoginResponse(true, registrationToken, null, null, null, null, 0, null);
    }

    public static AppleLoginResponse authenticated(AuthResponse response) {
        return new AppleLoginResponse(
                false,
                null,
                response.accessToken(),
                response.tokenType(),
                response.user(),
                response.refreshToken(),
                response.expiresInSeconds(),
                response.refreshExpiresAt()
        );
    }
}
