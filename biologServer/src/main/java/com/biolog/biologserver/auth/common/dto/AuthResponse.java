package com.biolog.biologserver.auth.common.dto;


public record AuthResponse(String accessToken, String tokenType, UserResponse user,
        String refreshToken, long expiresInSeconds, java.time.Instant refreshExpiresAt) {
}
