package com.biolog.biologserver.notification.controller;

import com.biolog.biologserver.auth.common.service.AuthenticatedUserService;
import com.biolog.biologserver.notification.service.NotificationService;
import com.biolog.biologserver.notification.service.PushTokenService;
import com.biolog.biologserver.user.domain.User;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class NotificationControllerTests {
    @Test
    void bulkReadUsesAuthenticatedRecipientAndReturnsNoContent() {
        AuthenticatedUserService authentication = mock(AuthenticatedUserService.class);
        NotificationService notifications = mock(NotificationService.class);
        NotificationController controller = new NotificationController(
                authentication, notifications, mock(PushTokenService.class));
        User user = mock(User.class);
        when(authentication.requireUser("test-authorization")).thenReturn(user);
        when(user.getId()).thenReturn(7);

        assertEquals(HttpStatus.NO_CONTENT, controller.markAllRead("test-authorization").getStatusCode());
        verify(notifications).markAllRead(7);
    }

    @Test
    void bulkReadRejectsUnauthenticatedRequestsBeforeUpdatingNotifications() {
        AuthenticatedUserService authentication = mock(AuthenticatedUserService.class);
        NotificationService notifications = mock(NotificationService.class);
        NotificationController controller = new NotificationController(
                authentication, notifications, mock(PushTokenService.class));
        when(authentication.requireUser("invalid-authorization"))
                .thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED));

        assertThrows(ResponseStatusException.class, () -> controller.markAllRead("invalid-authorization"));
        verifyNoInteractions(notifications);
    }
}
