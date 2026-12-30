package com.biolog.biologserver.auth.email.dto;

import jakarta.validation.constraints.Email;

import jakarta.validation.constraints.NotBlank;

import jakarta.validation.constraints.NotNull;

import jakarta.validation.constraints.NotEmpty;

import jakarta.validation.constraints.Size;

import java.util.List;

public record EmailSignUpRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 8, max = 20) String password,
        @NotNull String nickname,
        String description,
        @NotEmpty List<@NotNull Long> acceptedTermIds
) {
}
