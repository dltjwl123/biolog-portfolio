package com.biolog.biologserver.observation.dto;


import java.util.List;

public record ObservationMapResponse(List<ObservationMapMarkerResponse> markers) {
    public ObservationMapResponse {
        markers = List.copyOf(markers);
    }
}
