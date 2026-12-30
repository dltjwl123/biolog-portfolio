package com.biolog.biologserver.notification.event;

import java.util.UUID;

public record IdentificationOpinionNotificationCreatedEvent(
        UUID notificationId,
        Integer recipientId,
        UUID observationId,
        UUID opinionId,
        String actorNickname,
        String opinionSpeciesName
) {
}
