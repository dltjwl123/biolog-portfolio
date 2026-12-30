package com.biolog.biologserver.identification.dto;

import com.biolog.biologserver.identification.domain.IdentificationProvider;
import com.biolog.biologserver.identification.domain.PlantOrgan;
import com.fasterxml.jackson.annotation.JsonAlias;

import java.util.List;
import java.util.UUID;

public record PendingIdentification(
        UUID identificationId,
        Integer userId,
        IdentificationProvider provider,
        String modelVersion,
        List<IdentificationResponse.Candidate> candidates,
        List<Photo> photos,
        double latitude,
        double longitude,
        double accuracyMeters,
        long capturedAtEpochMillis,
        long locationMeasuredAtEpochMillis,
        @JsonAlias("locationEditable") boolean requiresUserSelectedLocation
) {
    public PendingIdentification(
            UUID identificationId,
            Integer userId,
            IdentificationProvider provider,
            String modelVersion,
            List<IdentificationResponse.Candidate> candidates,
            List<Photo> photos,
            double latitude,
            double longitude,
            double accuracyMeters,
            long capturedAtEpochMillis,
            long locationMeasuredAtEpochMillis
    ) {
        this(
                identificationId,
                userId,
                provider,
                modelVersion,
                candidates,
                photos,
                latitude,
                longitude,
                accuracyMeters,
                capturedAtEpochMillis,
                locationMeasuredAtEpochMillis,
                false
        );
    }

    public PendingIdentification(
            UUID identificationId,
            Integer userId,
            List<IdentificationResponse.Candidate> candidates,
            List<Photo> photos,
            double latitude,
            double longitude,
            double accuracyMeters,
            long capturedAtEpochMillis,
            long locationMeasuredAtEpochMillis
    ) {
        this(
                identificationId,
                userId,
                null,
                null,
                candidates,
                photos,
                latitude,
                longitude,
                accuracyMeters,
                capturedAtEpochMillis,
                locationMeasuredAtEpochMillis,
                false
        );
    }

    public PendingIdentification withCustomLocation(double customLatitude, double customLongitude) {
        return new PendingIdentification(
                identificationId,
                userId,
                provider,
                modelVersion,
                candidates,
                photos,
                customLatitude,
                customLongitude,
                0.0,
                capturedAtEpochMillis,
                capturedAtEpochMillis,
                true
        );
    }

    public record Photo(
            int imageIndex,
            String pendingKey,
            PlantOrgan organ,
            int width,
            int height,
            long originalSize,
            long optimizedSize
    ) {
    }
}
