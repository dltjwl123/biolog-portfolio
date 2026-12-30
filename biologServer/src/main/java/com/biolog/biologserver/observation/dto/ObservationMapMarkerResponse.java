package com.biolog.biologserver.observation.dto;

import com.biolog.biologserver.taxonomy.domain.SpeciesNames;

import java.time.Instant;
import java.util.UUID;

public record ObservationMapMarkerResponse(
        String type,
        UUID observationId,
        String koreanName,
        String englishName,
        String speciesName,
        String scientificName,
        double latitude,
        double longitude,
        Instant capturedAt,
        Boolean isMine,
        Boolean isUserSelectedLocation,
        Boolean isObscured,
        Long count
) {
    public static ObservationMapMarkerResponse cluster(
            double latitude,
            double longitude,
            long count
    ) {
        return new ObservationMapMarkerResponse(
                "cluster", null, null, null, null, null,
                latitude, longitude, null, null, null, null, count
        );
    }

    public static ObservationMapMarkerResponse observation(
            UUID observationId,
            String koreanName,
            String englishName,
            String scientificName,
            double latitude,
            double longitude,
            Instant capturedAt,
            boolean isMine,
            boolean isUserSelectedLocation
    ) {
        return observation(
                observationId, koreanName, englishName, scientificName,
                latitude, longitude, capturedAt, isMine, isUserSelectedLocation, false
        );
    }

    public static ObservationMapMarkerResponse observation(
            UUID observationId,
            String koreanName,
            String englishName,
            String scientificName,
            double latitude,
            double longitude,
            Instant capturedAt,
            boolean isMine,
            boolean isUserSelectedLocation,
            boolean isObscured
    ) {
        String speciesName = com.biolog.biologserver.taxonomy.domain.SpeciesNames.of(
                koreanName,
                englishName,
                scientificName
        ).speciesName();
        return new ObservationMapMarkerResponse(
                "observation",
                observationId,
                koreanName,
                englishName,
                speciesName,
                scientificName,
                latitude,
                longitude,
                capturedAt,
                isMine,
                isUserSelectedLocation,
                isObscured,
                null
        );
    }
}
