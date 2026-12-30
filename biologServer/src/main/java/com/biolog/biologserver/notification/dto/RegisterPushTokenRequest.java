package com.biolog.biologserver.notification.dto;

import com.biolog.biologserver.notification.domain.PushPlatform;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterPushTokenRequest(
        @NotNull
        @Pattern(regexp = "^(Expo|Exponent)PushToken\\[[^\\[\\]\\r\\n]{1,220}\\]$")
        String expoPushToken,

        @NotNull
        PushPlatform platform,

        @Size(max = 255)
        @Pattern(regexp = "^(|(Expo|Exponent)PushToken\\[[^\\[\\]\\r\\n]{1,220}\\])$")
        String previousExpoPushToken
) {
}
