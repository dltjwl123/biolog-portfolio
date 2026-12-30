package com.biolog.biologserver.notification.dto;

import com.biolog.biologserver.notification.domain.Notification;
import com.biolog.biologserver.observation.domain.Observation;
import com.biolog.biologserver.communityidentification.domain.CommunityIdentificationOpinion;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.taxonomy.domain.SpeciesNames;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(
        UUID notificationId,
        String type,
        UUID observationId,
        UUID opinionId,
        String observationSpeciesName,
        String opinionSpeciesName,
        Integer actorId,
        String actorNickname,
        boolean observationDeleted,
        boolean opinionDeleted,
        boolean actorDeleted,
        Instant createdAt,
        Instant readAt
) {
    private static final String IDENTIFICATION_OPINION = "IDENTIFICATION_OPINION";

    public static NotificationResponse from(Notification notification) {
        Observation observation = notification.getObservation();
        CommunityIdentificationOpinion opinion = notification.getIdentificationOpinion();
        User actor = notification.getActor();
        boolean actorDeleted = actor == null || actor.getDeletedAt() != null;
        String observationName = observation == null ? "삭제된 관찰" : SpeciesNames.of(
                observation.getSelectedKoreanName(),
                observation.getSelectedEnglishName(),
                observation.getSelectedScientificNameWithoutAuthor()
        ).speciesName();
        return new NotificationResponse(
                notification.getId(),
                IDENTIFICATION_OPINION,
                observation == null ? null : observation.getId(),
                opinion == null ? null : opinion.getId(),
                observationName,
                notification.getOpinionSpeciesName(),
                actorDeleted ? null : actor.getId(),
                actorDeleted ? "탈퇴한 사용자" : actor.getPublicNickname(),
                observation == null || observation.isDeleted(),
                opinion == null || opinion.isDeleted(),
                actorDeleted,
                notification.getCreatedAt(),
                notification.getReadAt()
        );
    }
}
