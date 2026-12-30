package com.biolog.biologserver.catalog.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PublicCatalogSpeciesResponse(
        String koreanName,
        String englishName,
        String speciesName,
        String scientificName,
        long observationCount,
        Instant firstObservedAt,
        Instant lastObservedAt,
        String representativeImageUrl,
        UUID representativeObservationId,
        List<PublicCatalogObservationResponse> observations,
        String nextCursor
) {
    public PublicCatalogSpeciesResponse {
        observations = List.copyOf(observations);
    }

    public PublicCatalogSpeciesResponse(
            String koreanName,
            String englishName,
            String speciesName,
            String scientificName,
            long observationCount,
            Instant firstObservedAt,
            Instant lastObservedAt,
            String representativeImageUrl,
            List<PublicCatalogObservationResponse> observations,
            String nextCursor
    ) {
        this(
                koreanName,
                englishName,
                speciesName,
                scientificName,
                observationCount,
                firstObservedAt,
                lastObservedAt,
                representativeImageUrl,
                null,
                observations,
                nextCursor
        );
    }
}
