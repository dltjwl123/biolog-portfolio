package com.biolog.biologserver.observation.dto;

import com.biolog.biologserver.observation.domain.ObservationVisibility;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record CreateObservationRequest(
        @NotBlank String saveToken,
        @Min(0) int selectedCandidateIndex,
        Boolean isInvisible,
        Double latitude,
        Double longitude,
        String visibility
) {
    public CreateObservationRequest(String saveToken, int selectedCandidateIndex) {
        this(saveToken, selectedCandidateIndex, false, null, null, null);
    }

    public CreateObservationRequest(String saveToken, int selectedCandidateIndex, boolean isInvisible) {
        this(saveToken, selectedCandidateIndex, isInvisible, null, null, null);
    }

    public CreateObservationRequest(
            String saveToken,
            int selectedCandidateIndex,
            boolean isInvisible,
            Double latitude,
            Double longitude
    ) {
        this(saveToken, selectedCandidateIndex, isInvisible, latitude, longitude, null);
    }

    public ObservationVisibility resolvedVisibility() {
        return ObservationVisibility.from(visibility, isInvisible);
    }
}
