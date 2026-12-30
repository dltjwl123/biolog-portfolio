package com.biolog.biologserver.accountdeletion.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AccountDeletionRequest(
        @NotBlank @Size(min = 2, max = 20) String nickname,
        @NotBlank @Email @Size(max = 254) String recoveryEmail,
        @NotBlank @Pattern(regexp = "\\d{6}") String verificationCode,
        @AssertTrue boolean agreedToDeletion
) {
}
