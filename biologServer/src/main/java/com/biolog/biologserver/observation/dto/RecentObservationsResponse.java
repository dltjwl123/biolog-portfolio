package com.biolog.biologserver.observation.dto;

import java.util.List;

public record RecentObservationsResponse(List<RecentObservationResponse> observations) {
    public RecentObservationsResponse {
        observations = List.copyOf(observations);
    }
}
