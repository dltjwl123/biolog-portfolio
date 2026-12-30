package com.biolog.biologserver.observation.dto;

import com.biolog.biologserver.observation.domain.ObservationVisibility;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public record UpdateObservationRequest(
        Boolean isInvisible,
        String visibility
) {
    public UpdateObservationRequest(Boolean isInvisible) {
        this(isInvisible, null);
    }

    public ObservationVisibility resolvedVisibility() {
        if ((visibility == null || visibility.isBlank()) && isInvisible == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "공개 설정을 선택해 주세요.");
        }
        return ObservationVisibility.from(visibility, isInvisible);
    }
}
