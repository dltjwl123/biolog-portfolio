package com.biolog.biologserver.auth.email.verification.dto;

import jakarta.validation.constraints.Email;

import jakarta.validation.constraints.NotBlank;

import jakarta.validation.constraints.Size;

public record SendEmailVerificationRequest(
        @NotBlank @Email @Size(max = 254) String email
) {
}
