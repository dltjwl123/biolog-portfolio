package com.biolog.biologserver.observation.dto;


import java.util.List;

public record ObservationAiIdentificationResponse(
        String provider,
        String modelVersion,
        int selectedCandidateIndex,
        List<ObservationAiCandidateResponse> candidates
) {
}
