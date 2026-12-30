package com.biolog.biologserver.notification.service;

import com.biolog.biologserver.notification.client.ExpoPushClient;
import com.biolog.biologserver.notification.client.dto.ExpoPushReceipt;
import com.biolog.biologserver.notification.client.dto.ExpoPushReceiptResponse;
import com.biolog.biologserver.notification.domain.PushReceiptCheck;
import com.biolog.biologserver.notification.repository.PushReceiptCheckRepository;
import com.biolog.biologserver.notification.repository.PushTokenRepository;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PushReceiptCheckServiceTests {
    private static final String TICKET_ID = "ticket-id";
    private static final String TOKEN = "ExpoPushToken[test-token]";

    @Test
    void removesACompletedReceiptCheck() {
        TestContext context = context();
        when(context.client().getReceipts(List.of(TICKET_ID)))
                .thenReturn(response(new ExpoPushReceipt("ok", null, null)));

        context.service().checkPendingReceipts();

        verify(context.receiptRepository()).delete(context.check());
        verify(context.tokenRepository(), never())
                .deleteIfNotRegisteredAfter(any(), any(), any());
    }

    @Test
    void removesAnUnregisteredTokenOnlyIfItWasNotRegisteredAgain() {
        TestContext context = context();
        when(context.tokenRepository().deleteIfNotRegisteredAfter(any(), any(), any()))
                .thenReturn(1);
        when(context.client().getReceipts(List.of(TICKET_ID)))
                .thenReturn(response(new ExpoPushReceipt(
                        "error",
                        "Device is not registered",
                        new ExpoPushReceipt.Details("DeviceNotRegistered")
                )));

        context.service().checkPendingReceipts();

        UUID pushTokenId = context.check().getPushTokenId();
        Instant sentAt = context.check().getSentAt();
        verify(context.tokenRepository()).deleteIfNotRegisteredAfter(
                eq(pushTokenId),
                eq(TOKEN),
                eq(sentAt)
        );
        verify(context.receiptRepository(), never()).delete(context.check());
    }

    @Test
    void removesOnlyTheReceiptWhenTheTokenWasRegisteredAgain() {
        TestContext context = context();
        when(context.tokenRepository().deleteIfNotRegisteredAfter(any(), any(), any()))
                .thenReturn(0);
        when(context.client().getReceipts(List.of(TICKET_ID)))
                .thenReturn(response(new ExpoPushReceipt(
                        "error",
                        "Device is not registered",
                        new ExpoPushReceipt.Details("DeviceNotRegistered")
                )));

        context.service().checkPendingReceipts();

        verify(context.receiptRepository()).delete(context.check());
    }

    @Test
    void retriesWhenAReceiptIsNotAvailableYet() {
        TestContext context = context();
        when(context.client().getReceipts(List.of(TICKET_ID)))
                .thenReturn(new ExpoPushReceiptResponse(Map.of(), List.of()));

        context.service().checkPendingReceipts();

        verify(context.check()).scheduleRetry(any(Instant.class));
        verify(context.receiptRepository()).save(context.check());
        verify(context.receiptRepository(), never()).delete(context.check());
    }

    @Test
    void discardsAReceiptCheckAfterTheLastAttempt() {
        TestContext context = context();
        when(context.check().getAttemptCount()).thenReturn(2);
        when(context.client().getReceipts(List.of(TICKET_ID)))
                .thenReturn(new ExpoPushReceiptResponse(Map.of(), List.of()));

        context.service().checkPendingReceipts();

        verify(context.receiptRepository()).delete(context.check());
        verify(context.check(), never()).scheduleRetry(any());
    }

    private static TestContext context() {
        PushReceiptCheckRepository receiptRepository = mock(PushReceiptCheckRepository.class);
        PushTokenRepository tokenRepository = mock(PushTokenRepository.class);
        ExpoPushClient client = mock(ExpoPushClient.class);
        PushReceiptCheck check = mock(PushReceiptCheck.class);
        when(check.getNotificationId()).thenReturn(UUID.randomUUID());
        when(check.getPushTokenId()).thenReturn(UUID.randomUUID());
        when(check.getExpoPushToken()).thenReturn(TOKEN);
        when(check.getExpoTicketId()).thenReturn(TICKET_ID);
        when(check.getSentAt()).thenReturn(Instant.now().minusSeconds(900));
        when(receiptRepository.findTop1000ByNextCheckAtLessThanEqualOrderByNextCheckAtAsc(any()))
                .thenReturn(List.of(check));
        return new TestContext(
                receiptRepository,
                tokenRepository,
                client,
                check,
                new PushReceiptCheckService(receiptRepository, tokenRepository, client)
        );
    }

    private static ExpoPushReceiptResponse response(ExpoPushReceipt receipt) {
        return new ExpoPushReceiptResponse(Map.of(TICKET_ID, receipt), List.of());
    }

    private record TestContext(
            PushReceiptCheckRepository receiptRepository,
            PushTokenRepository tokenRepository,
            ExpoPushClient client,
            PushReceiptCheck check,
            PushReceiptCheckService service
    ) {
    }
}
