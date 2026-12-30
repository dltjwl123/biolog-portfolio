package com.biolog.biologserver.notification.dto;

import java.util.List;

public record NotificationsResponse(
        List<NotificationResponse> notifications,
        String nextCursor,
        long unreadCount
) {
}
