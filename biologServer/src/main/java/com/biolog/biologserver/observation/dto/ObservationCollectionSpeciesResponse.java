package com.biolog.biologserver.observation.dto;


import java.time.Instant;
import java.util.List;

public record ObservationCollectionSpeciesResponse(
        String koreanName,
        String englishName,
        String speciesName,
        String scientificName,
        long observationCount,
        Instant firstObservedAt,
        Instant lastObservedAt,
        String representativeImageUrl,
        List<ObservationCollectionSpeciesObservationResponse> observations,
        String nextCursor
) {
    public ObservationCollectionSpeciesResponse {
        observations = List.copyOf(observations);
    }
}
