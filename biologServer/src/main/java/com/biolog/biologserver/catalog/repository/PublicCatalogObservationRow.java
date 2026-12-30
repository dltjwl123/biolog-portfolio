package com.biolog.biologserver.catalog.repository;

import java.time.Instant;
import java.util.UUID;

public record PublicCatalogObservationRow(
        UUID observationId,
        Instant capturedAt,
        String photoKey
) {
}
