package com.biolog.biologserver.auth.email.passwordreset.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CompletePasswordResetRequest(
        @NotBlank @Size(max = 2048) String resetToken,
        @NotBlank @Size(min = 8, max = 20) String newPassword
) {
}
