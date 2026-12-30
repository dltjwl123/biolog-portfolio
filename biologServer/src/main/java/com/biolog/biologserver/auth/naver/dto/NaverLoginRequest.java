package com.biolog.biologserver.auth.naver.dto;

import jakarta.validation.constraints.NotBlank;

public record NaverLoginRequest(@NotBlank String accessToken) {
}
