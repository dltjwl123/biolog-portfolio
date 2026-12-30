package com.biolog.biologserver.observation.dto;

import com.biolog.biologserver.observation.domain.Observation;

import java.time.Instant;
import java.util.UUID;

public record ObservationResponse(
        UUID observationId,
        int photoCount,
        Instant createdAt,
        boolean isInvisible,
        String visibility
) {
    public static ObservationResponse from(Observation observation) {
        return new ObservationResponse(
                observation.getId(),
                observation.getPhotoCount(),
                observation.getCreatedAt(),
                observation.isInvisible(),
                visibilityValue(observation)
        );
    }

    private static String visibilityValue(Observation observation) {
        if (observation.isInvisible()) {
            return "private";
        }
        return observation.isObscured() ? "obscured" : "public";
    }
}
