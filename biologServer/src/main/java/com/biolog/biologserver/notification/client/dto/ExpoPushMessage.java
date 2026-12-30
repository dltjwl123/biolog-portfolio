package com.biolog.biologserver.notification.client.dto;

import java.util.Map;

public record ExpoPushMessage(
        String to,
        String title,
        String body,
        String sound,
        String channelId,
        Map<String, String> data
) {
}
