package com.biolog.biologserver.auth.google.dto;

import jakarta.validation.constraints.NotBlank;

import jakarta.validation.constraints.Email;

import jakarta.validation.constraints.NotNull;

import jakarta.validation.constraints.Size;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record CompleteGoogleRegistrationRequest(
        @NotBlank String registrationToken,
        @NotNull String nickname,
        String description,
        @NotBlank @Email @Size(max = 254) String recoveryEmail,
        @NotEmpty List<@NotNull Long> acceptedTermIds
) {
}
