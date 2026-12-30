package com.biolog.biologserver.observation.dto;

import com.biolog.biologserver.observation.domain.Observation;
import com.biolog.biologserver.taxonomy.domain.SpeciesNames;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ObservationDetailResponse(
        UUID observationId,
        String koreanName,
        String englishName,
        String speciesName,
        String scientificName,
        double latitude,
        double longitude,
        boolean isUserSelectedLocation,
        Instant capturedAt,
        boolean isMine,
        boolean isInvisible,
        String visibility,
        Integer observerId,
        String observerNickname,
        String observerThumbnailUrl,
        String imageUrl,
        List<ObservationDetailPhotoResponse> photos,
        ObservationAiIdentificationResponse aiIdentification
) {
    public ObservationDetailResponse(
            UUID observationId,
            String koreanName,
            String englishName,
            String speciesName,
            String scientificName,
            double latitude,
            double longitude,
            boolean isUserSelectedLocation,
            Instant capturedAt,
            boolean isMine,
            boolean isInvisible,
            Integer observerId,
            String observerNickname,
            String observerThumbnailUrl,
            String imageUrl,
            List<ObservationDetailPhotoResponse> photos,
            ObservationAiIdentificationResponse aiIdentification
    ) {
        this(
                observationId, koreanName, englishName, speciesName, scientificName,
                latitude, longitude, isUserSelectedLocation, capturedAt, isMine,
                isInvisible, isInvisible ? "private" : "public", observerId,
                observerNickname, observerThumbnailUrl, imageUrl, photos, aiIdentification
        );
    }

    public static ObservationDetailResponse from(
            Observation observation,
            Integer currentUserId,
            String observerThumbnailUrl,
            List<ObservationDetailPhotoResponse> photos,
            ObservationAiIdentificationResponse aiIdentification
    ) {
        String koreanName = observation.getSelectedKoreanName();
        String englishName = observation.getSelectedEnglishName();
        String scientificName = observation.getSelectedScientificNameWithoutAuthor();
        String speciesName = com.biolog.biologserver.taxonomy.domain.SpeciesNames.of(
                koreanName,
                englishName,
                scientificName
        ).speciesName();
        boolean isMine = observation.getUser().getId().equals(currentUserId);
        boolean useObscuredLocation = observation.isObscured() && !isMine;
        double latitude = useObscuredLocation
                ? observation.getObscuredLatitude()
                : observation.getLatitude();
        double longitude = useObscuredLocation
                ? observation.getObscuredLongitude()
                : observation.getLongitude();
        return new ObservationDetailResponse(
                observation.getId(),
                koreanName,
                englishName,
                speciesName,
                scientificName,
                latitude,
                longitude,
                observation.isUserSelectedLocation(),
                observation.getCapturedAt(),
                isMine,
                observation.isInvisible(),
                visibilityValue(observation),
                observation.getUser().getId(),
                observation.getUser().getPublicNickname(),
                observerThumbnailUrl,
                photos.isEmpty() ? null : photos.getFirst().imageUrl(),
                photos,
                aiIdentification
        );
    }

    private static String visibilityValue(Observation observation) {
        if (observation.isInvisible()) {
            return "private";
        }
        return observation.isObscured() ? "obscured" : "public";
    }
}
