package com.biolog.biologserver.user.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateNicknameRequest(@NotNull String nickname) {
}
