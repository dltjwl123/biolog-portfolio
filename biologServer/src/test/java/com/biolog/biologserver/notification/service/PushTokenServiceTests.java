package com.biolog.biologserver.notification.service;

import com.biolog.biologserver.notification.domain.PushPlatform;
import com.biolog.biologserver.notification.domain.PushToken;
import com.biolog.biologserver.notification.dto.RegisterPushTokenRequest;
import com.biolog.biologserver.notification.repository.PushTokenRepository;
import com.biolog.biologserver.user.domain.User;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PushTokenServiceTests {
    private static final String TOKEN = "ExpoPushToken[test-token]";

    @Test
    void registersANewToken() {
        PushTokenRepository repository = mock(PushTokenRepository.class);
        PushTokenService service = new PushTokenService(repository);
        User user = user(1);
        when(repository.findByExpoPushToken(TOKEN)).thenReturn(Optional.empty());

        service.register(user, request(TOKEN, null));

        verify(repository).save(any(PushToken.class));
        verify(repository, never()).deleteByExpoPushTokenAndUserId(any(), any());
    }

    @Test
    void replacesThePreviousTokenForTheSameUser() {
        PushTokenRepository repository = mock(PushTokenRepository.class);
        PushTokenService service = new PushTokenService(repository);
        User user = user(1);
        String previousToken = "ExpoPushToken[previous-token]";
        when(repository.findByExpoPushToken(TOKEN)).thenReturn(Optional.empty());

        service.register(user, request(TOKEN, previousToken));

        verify(repository).save(any(PushToken.class));
        verify(repository).deleteByExpoPushTokenAndUserId(previousToken, 1);
    }

    @Test
    void unregistersOnlyTheCurrentUsersToken() {
        PushTokenRepository repository = mock(PushTokenRepository.class);
        PushTokenService service = new PushTokenService(repository);

        service.unregister(1, TOKEN);

        verify(repository).deleteByExpoPushTokenAndUserId(TOKEN, 1);
    }

    private static RegisterPushTokenRequest request(
            String token,
            String previousToken
    ) {
        return new RegisterPushTokenRequest(token, PushPlatform.ANDROID, previousToken);
    }

    private static User user(int id) {
        User user = mock(User.class);
        when(user.getId()).thenReturn(id);
        return user;
    }
}
