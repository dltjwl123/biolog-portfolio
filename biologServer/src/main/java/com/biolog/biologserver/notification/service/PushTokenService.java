package com.biolog.biologserver.notification.service;

import com.biolog.biologserver.notification.domain.PushToken;
import com.biolog.biologserver.notification.dto.RegisterPushTokenRequest;
import com.biolog.biologserver.notification.repository.PushTokenRepository;
import com.biolog.biologserver.user.domain.User;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PushTokenService {
    private final PushTokenRepository pushTokenRepository;

    public PushTokenService(PushTokenRepository pushTokenRepository) {
        this.pushTokenRepository = pushTokenRepository;
    }

    @Transactional
    public void register(User user, RegisterPushTokenRequest request) {
        PushToken token = pushTokenRepository.findByExpoPushToken(request.expoPushToken())
                .map(existing -> {
                    existing.registerTo(user, request.platform());
                    return existing;
                })
                .orElseGet(() -> PushToken.create(
                        user,
                        request.expoPushToken(),
                        request.platform()
                ));
        pushTokenRepository.save(token);

        String previousToken = request.previousExpoPushToken();
        if (previousToken != null
                && !previousToken.isBlank()
                && !previousToken.equals(request.expoPushToken())) {
            pushTokenRepository.deleteByExpoPushTokenAndUserId(previousToken, user.getId());
        }
    }

    @Transactional
    public void unregister(Integer userId, String expoPushToken) {
        pushTokenRepository.deleteByExpoPushTokenAndUserId(expoPushToken, userId);
    }
}
