package com.biolog.biologserver.observation.dto;


import java.util.List;

public record ObservationCollectionPreview(
        int speciesCount,
        long observationCount,
        long invisibleObservationCount,
        List<ObservationCollectionEntryResponse> entries
) {
    public ObservationCollectionPreview {
        entries = List.copyOf(entries);
    }
}
