package com.biolog.biologserver.auth.kakao.dto;

import com.biolog.biologserver.auth.common.dto.AuthResponse;

import com.biolog.biologserver.auth.common.dto.UserResponse;


public record KakaoLoginResponse(
        boolean registrationRequired,
        String registrationToken,
        String accessToken,
        String tokenType,
        UserResponse user,
        String refreshToken, long expiresInSeconds, java.time.Instant refreshExpiresAt
) {

    public static KakaoLoginResponse registrationRequired(String registrationToken) {
        return new KakaoLoginResponse(true, registrationToken, null, null, null, null, 0, null);
    }

    public static KakaoLoginResponse authenticated(AuthResponse response) {
        return new KakaoLoginResponse(
                false,
                null,
                response.accessToken(),
                response.tokenType(),
                response.user(), response.refreshToken(), response.expiresInSeconds(), response.refreshExpiresAt()
        );
    }
}
