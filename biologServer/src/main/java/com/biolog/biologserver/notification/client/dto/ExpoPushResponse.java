package com.biolog.biologserver.notification.client.dto;

import java.util.List;

public record ExpoPushResponse(
        List<ExpoPushTicket> data,
        List<ExpoPushError> errors
) {
    public ExpoPushResponse(List<ExpoPushTicket> data) {
        this(data, List.of());
    }
}
