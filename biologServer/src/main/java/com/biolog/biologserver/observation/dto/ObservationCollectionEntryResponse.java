package com.biolog.biologserver.observation.dto;


import java.time.Instant;

public record ObservationCollectionEntryResponse(
        String koreanName,
        String englishName,
        String speciesName,
        String scientificName,
        long observationCount,
        long invisibleObservationCount,
        Instant firstObservedAt,
        Instant lastObservedAt,
        String representativeImageUrl
) {
}
