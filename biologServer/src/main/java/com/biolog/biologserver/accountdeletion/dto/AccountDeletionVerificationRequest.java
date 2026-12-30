package com.biolog.biologserver.accountdeletion.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AccountDeletionVerificationRequest(
        @NotBlank @Size(min = 2, max = 20) String nickname,
        @NotBlank @Email @Size(max = 254) String recoveryEmail
) {
}
