package com.biolog.biologserver.auth.apple.dto;

import jakarta.validation.constraints.NotBlank;

public record AppleLoginRequest(@NotBlank String idToken, @NotBlank String nonce, @NotBlank String authorizationCode) {
    @Override
    public String toString() {
        return "AppleLoginRequest[redacted]";
    }
}
