package com.biolog.biologserver.notification.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record UnregisterPushTokenRequest(
        @NotNull
        @Pattern(regexp = "^(Expo|Exponent)PushToken\\[[^\\[\\]\\r\\n]{1,220}\\]$")
        String expoPushToken
) {
}
