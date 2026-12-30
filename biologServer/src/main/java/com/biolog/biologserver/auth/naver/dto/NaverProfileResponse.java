package com.biolog.biologserver.auth.naver.dto;

public record NaverProfileResponse(
        String resultcode,
        String message,
        Profile response
) {
    public record Profile(String id) {
    }
}
