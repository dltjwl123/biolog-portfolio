package com.biolog.biologserver.observation.repository;


import java.time.Instant;
import java.util.UUID;

public record ObservationMapPointProjection(
        UUID observationId,
        String koreanName,
        String englishName,
        String scientificName,
        double latitude,
        double longitude,
        boolean isUserSelectedLocation,
        boolean isObscured,
        Instant capturedAt,
        Integer ownerId
) {
    public ObservationMapPointProjection(
            UUID observationId,
            String koreanName,
            String englishName,
            String scientificName,
            double latitude,
            double longitude,
            boolean isUserSelectedLocation,
            Instant capturedAt,
            Integer ownerId
    ) {
        this(
                observationId, koreanName, englishName, scientificName,
                latitude, longitude, isUserSelectedLocation, false, capturedAt, ownerId
        );
    }
}
