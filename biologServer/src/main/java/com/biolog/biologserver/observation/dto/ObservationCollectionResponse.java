package com.biolog.biologserver.observation.dto;


import java.util.List;

public record ObservationCollectionResponse(
        int speciesCount,
        long observationCount,
        List<ObservationCollectionEntryResponse> entries,
        String nextCursor
) {
    public ObservationCollectionResponse {
        entries = List.copyOf(entries);
    }
}
