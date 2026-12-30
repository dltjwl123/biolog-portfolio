package com.biolog.biologserver.user.dto;


import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UserDeactivationRequest(
        @NotBlank
        @Size(max = 20)
        String nickname
) {
}
