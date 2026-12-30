package com.biolog.biologserver.observation.dto;


import java.time.Instant;
import java.util.UUID;

public record ObservationCollectionSpeciesObservationResponse(
        UUID observationId,
        Instant capturedAt,
        String imageUrl,
        boolean isInvisible
) {
}
