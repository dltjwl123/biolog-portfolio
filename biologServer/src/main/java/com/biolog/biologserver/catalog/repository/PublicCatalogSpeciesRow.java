package com.biolog.biologserver.catalog.repository;

import java.time.Instant;
import java.util.UUID;

public record PublicCatalogSpeciesRow(
        String koreanName,
        String englishName,
        String speciesName,
        String scientificName,
        String normalizedScientificName,
        long observationCount,
        Instant firstObservedAt,
        Instant lastObservedAt,
        String representativePhotoKey,
        UUID representativeObservationId
) {
    public PublicCatalogSpeciesRow(
            String koreanName,
            String englishName,
            String speciesName,
            String scientificName,
            String normalizedScientificName,
            long observationCount,
            Instant firstObservedAt,
            Instant lastObservedAt,
            String representativePhotoKey
    ) {
        this(
                koreanName,
                englishName,
                speciesName,
                scientificName,
                normalizedScientificName,
                observationCount,
                firstObservedAt,
                lastObservedAt,
                representativePhotoKey,
                null
        );
    }
}
