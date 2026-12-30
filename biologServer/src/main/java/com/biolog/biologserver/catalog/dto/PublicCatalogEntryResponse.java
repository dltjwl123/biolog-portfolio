package com.biolog.biologserver.catalog.dto;

import java.util.UUID;

public record PublicCatalogEntryResponse(
        String koreanName,
        String englishName,
        String speciesName,
        String scientificName,
        long observationCount,
        String representativeImageUrl,
        UUID representativeObservationId
) {
    public PublicCatalogEntryResponse(
            String koreanName,
            String englishName,
            String speciesName,
            String scientificName,
            long observationCount,
            String representativeImageUrl
    ) {
        this(
                koreanName,
                englishName,
                speciesName,
                scientificName,
                observationCount,
                representativeImageUrl,
                null
        );
    }
}
