package com.biolog.biologserver.auth.naver.dto;

import com.biolog.biologserver.auth.common.dto.AuthResponse;

import com.biolog.biologserver.auth.common.dto.UserResponse;


public record NaverLoginResponse(
        boolean registrationRequired,
        String registrationToken,
        String accessToken,
        String tokenType,
        UserResponse user,
        String refreshToken, long expiresInSeconds, java.time.Instant refreshExpiresAt
) {

    public static NaverLoginResponse registrationRequired(String registrationToken) {
        return new NaverLoginResponse(true, registrationToken, null, null, null, null, 0, null);
    }

    public static NaverLoginResponse authenticated(AuthResponse response) {
        return new NaverLoginResponse(
                false,
                null,
                response.accessToken(),
                response.tokenType(),
                response.user(), response.refreshToken(), response.expiresInSeconds(), response.refreshExpiresAt()
        );
    }
}
