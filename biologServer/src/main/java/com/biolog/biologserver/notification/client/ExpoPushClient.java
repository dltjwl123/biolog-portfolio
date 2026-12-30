package com.biolog.biologserver.notification.client;

import com.biolog.biologserver.notification.client.dto.ExpoPushMessage;
import com.biolog.biologserver.notification.client.dto.ExpoPushResponse;
import com.biolog.biologserver.notification.client.dto.ExpoPushReceiptResponse;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Component
public class ExpoPushClient {
    private final RestClient restClient;

    public ExpoPushClient(@Qualifier("expoPushRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    public ExpoPushResponse send(List<ExpoPushMessage> messages) {
        return restClient.post()
                .uri("/--/api/v2/push/send")
                .body(messages)
                .retrieve()
                .body(ExpoPushResponse.class);
    }

    public ExpoPushReceiptResponse getReceipts(List<String> ticketIds) {
        return restClient.post()
                .uri("/--/api/v2/push/getReceipts")
                .body(Map.of("ids", ticketIds))
                .retrieve()
                .body(ExpoPushReceiptResponse.class);
    }
}
