package com.biolog.biologserver.notification.client.dto;

public record ExpoPushReceipt(
        String status,
        String message,
        Details details
) {
    public boolean isDeviceNotRegistered() {
        return details != null && "DeviceNotRegistered".equals(details.error());
    }

    public record Details(String error) {
    }
}
