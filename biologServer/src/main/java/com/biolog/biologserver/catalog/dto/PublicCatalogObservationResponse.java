package com.biolog.biologserver.catalog.dto;

import java.time.Instant;
import java.util.UUID;

public record PublicCatalogObservationResponse(
        UUID observationId,
        Instant capturedAt,
        String imageUrl
) {
}
