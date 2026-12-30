package com.biolog.biologserver.notification.service;

import com.biolog.biologserver.notification.client.ExpoPushClient;
import com.biolog.biologserver.notification.client.dto.ExpoPushMessage;
import com.biolog.biologserver.notification.client.dto.ExpoPushResponse;
import com.biolog.biologserver.notification.client.dto.ExpoPushTicket;
import com.biolog.biologserver.notification.domain.PushReceiptCheck;
import com.biolog.biologserver.notification.domain.PushToken;
import com.biolog.biologserver.notification.event.IdentificationOpinionNotificationCreatedEvent;
import com.biolog.biologserver.notification.repository.PushReceiptCheckRepository;
import com.biolog.biologserver.notification.repository.PushTokenRepository;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PushNotificationDeliveryServiceTests {
    private static final String TOKEN = "ExpoPushToken[test-token]";

    @Test
    void sendsIdentificationOpinionPushData() {
        PushTokenRepository repository = mock(PushTokenRepository.class);
        PushReceiptCheckRepository receiptRepository = mock(PushReceiptCheckRepository.class);
        ExpoPushClient client = mock(ExpoPushClient.class);
        PushNotificationDeliveryService service =
                new PushNotificationDeliveryService(repository, receiptRepository, client);
        PushToken pushToken = token(TOKEN);
        IdentificationOpinionNotificationCreatedEvent event = event();
        String ticketId = UUID.randomUUID().toString();
        when(repository.findAllByUserId(1)).thenReturn(List.of(pushToken));
        when(client.send(anyList()))
                .thenReturn(new ExpoPushResponse(List.of(
                        new ExpoPushTicket("ok", ticketId, null, null)
                )));

        service.deliver(event);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ExpoPushMessage>> captor = ArgumentCaptor.forClass(List.class);
        verify(client).send(captor.capture());
        ExpoPushMessage message = captor.getValue().getFirst();
        assertEquals(TOKEN, message.to());
        assertEquals("identification-opinions", message.channelId());
        assertEquals(event.notificationId().toString(), message.data().get("notificationId"));
        assertEquals(event.observationId().toString(), message.data().get("observationId"));
        assertEquals(event.opinionId().toString(), message.data().get("opinionId"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PushReceiptCheck>> receiptCaptor = ArgumentCaptor.forClass(List.class);
        verify(receiptRepository).saveAll(receiptCaptor.capture());
        PushReceiptCheck receiptCheck = receiptCaptor.getValue().getFirst();
        assertEquals(ticketId, receiptCheck.getExpoTicketId());
        assertEquals(event.notificationId(), receiptCheck.getNotificationId());
        assertSame(pushToken, receiptCheck.getPushToken());
    }

    @Test
    void removesADeviceNotRegisteredToken() {
        PushTokenRepository repository = mock(PushTokenRepository.class);
        PushReceiptCheckRepository receiptRepository = mock(PushReceiptCheckRepository.class);
        ExpoPushClient client = mock(ExpoPushClient.class);
        PushNotificationDeliveryService service =
                new PushNotificationDeliveryService(repository, receiptRepository, client);
        PushToken pushToken = token(TOKEN);
        when(repository.findAllByUserId(1)).thenReturn(List.of(pushToken));
        when(client.send(anyList()))
                .thenReturn(new ExpoPushResponse(List.of(new ExpoPushTicket(
                        "error",
                        null,
                        "Device is not registered",
                        new ExpoPushTicket.Details("DeviceNotRegistered")
                ))));

        service.deliver(event());

        verify(repository).deleteIfNotRegisteredAfter(
                eq(pushToken.getId()),
                eq(TOKEN),
                any()
        );
        verify(receiptRepository, never()).saveAll(anyList());
    }

    @Test
    void doesNotCallExpoWhenTheUserHasNoRegisteredDevice() {
        PushTokenRepository repository = mock(PushTokenRepository.class);
        PushReceiptCheckRepository receiptRepository = mock(PushReceiptCheckRepository.class);
        ExpoPushClient client = mock(ExpoPushClient.class);
        PushNotificationDeliveryService service =
                new PushNotificationDeliveryService(repository, receiptRepository, client);
        when(repository.findAllByUserId(1)).thenReturn(List.of());

        service.deliver(event());

        verify(client, never()).send(anyList());
        verify(receiptRepository, never()).saveAll(anyList());
    }

    private static PushToken token(String value) {
        PushToken token = mock(PushToken.class);
        when(token.getId()).thenReturn(UUID.randomUUID());
        when(token.getExpoPushToken()).thenReturn(value);
        return token;
    }

    private static IdentificationOpinionNotificationCreatedEvent event() {
        return new IdentificationOpinionNotificationCreatedEvent(
                UUID.randomUUID(),
                1,
                UUID.randomUUID(),
                UUID.randomUUID(),
                "동정자",
                "단풍나무"
        );
    }
}
