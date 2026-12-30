package com.biolog.biologserver.notification.client.dto;

import java.util.List;
import java.util.Map;

public record ExpoPushReceiptResponse(
        Map<String, ExpoPushReceipt> data,
        List<ExpoPushError> errors
) {
}
