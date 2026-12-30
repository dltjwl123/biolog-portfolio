package com.biolog.biologserver.notification.controller;

import com.biolog.biologserver.auth.common.service.AuthenticatedUserService;
import com.biolog.biologserver.notification.dto.NotificationResponse;
import com.biolog.biologserver.notification.dto.NotificationsResponse;
import com.biolog.biologserver.notification.dto.RegisterPushTokenRequest;
import com.biolog.biologserver.notification.dto.UnregisterPushTokenRequest;
import com.biolog.biologserver.notification.dto.UnreadNotificationCountResponse;
import com.biolog.biologserver.notification.service.NotificationService;
import com.biolog.biologserver.notification.service.PushTokenService;
import com.biolog.biologserver.user.domain.User;

import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final AuthenticatedUserService authenticatedUserService;
    private final NotificationService notificationService;
    private final PushTokenService pushTokenService;

    public NotificationController(
            AuthenticatedUserService authenticatedUserService,
            NotificationService notificationService,
            PushTokenService pushTokenService
    ) {
        this.authenticatedUserService = authenticatedUserService;
        this.notificationService = notificationService;
        this.pushTokenService = pushTokenService;
    }

    @GetMapping
    public ResponseEntity<NotificationsResponse> findAll(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @RequestParam(required = false) String cursor
    ) {
        User user = authenticatedUserService.requireUser(authorization);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore().cachePrivate())
                .body(notificationService.findAll(user.getId(), cursor));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<UnreadNotificationCountResponse> countUnread(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization
    ) {
        User user = authenticatedUserService.requireUser(authorization);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore().cachePrivate())
                .body(notificationService.countUnread(user.getId()));
    }

    @PatchMapping("/{notificationId}/read")
    public NotificationResponse markRead(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @PathVariable UUID notificationId
    ) {
        User user = authenticatedUserService.requireUser(authorization);
        return notificationService.markRead(notificationId, user.getId());
    }

    @PatchMapping("/read-all")
    public ResponseEntity<Void> markAllRead(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization
    ) {
        User user = authenticatedUserService.requireUser(authorization);
        notificationService.markAllRead(user.getId());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/push-token")
    public ResponseEntity<Void> registerPushToken(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody RegisterPushTokenRequest request
    ) {
        User user = authenticatedUserService.requireUser(authorization);
        pushTokenService.register(user, request);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/push-token")
    public ResponseEntity<Void> unregisterPushToken(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody UnregisterPushTokenRequest request
    ) {
        User user = authenticatedUserService.requireUser(authorization);
        pushTokenService.unregister(user.getId(), request.expoPushToken());
        return ResponseEntity.noContent().build();
    }
}
