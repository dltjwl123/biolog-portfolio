package com.biolog.biologserver.notification.client.dto;

public record ExpoPushTicket(
        String status,
        String id,
        String message,
        Details details
) {
    public boolean isDeviceNotRegistered() {
        return details != null && "DeviceNotRegistered".equals(details.error());
    }

    public record Details(String error) {
    }
}
