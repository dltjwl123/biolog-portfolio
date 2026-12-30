package com.biolog.biologserver.observation.dto;

import java.time.Instant;
import java.util.UUID;

public record RecentObservationResponse(
        UUID observationId,
        String koreanName,
        String englishName,
        String speciesName,
        String scientificName,
        Instant capturedAt,
        Integer observerId,
        String observerNickname,
        String representativeImageUrl
) {
}
