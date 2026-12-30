package com.biolog.biologserver.communityidentification.dto;

import com.biolog.biologserver.communityidentification.repository.MyIdentificationOpinionProjection;
import com.biolog.biologserver.taxonomy.domain.SpeciesNames;

import java.time.Instant;
import java.util.UUID;

public record MyIdentificationOpinionResponse(
        UUID opinionId,
        UUID observationId,
        boolean observationInvisible,
        boolean observationDeleted,
        String observationImageUrl,
        String observationSpeciesName,
        String observationScientificName,
        String observerNickname,
        Instant capturedAt,
        String opinionSpeciesName,
        String opinionScientificName,
        String description,
        Instant createdAt,
        Instant updatedAt,
        boolean edited
) {
    public static MyIdentificationOpinionResponse from(
            MyIdentificationOpinionProjection projection,
            String observationImageUrl
    ) {
        SpeciesNames observationNames = SpeciesNames.of(
                projection.getObservationKoreanName(),
                projection.getObservationEnglishName(),
                projection.getObservationScientificName()
        );
        SpeciesNames opinionNames = SpeciesNames.of(
                projection.getOpinionKoreanName(),
                projection.getOpinionEnglishName(),
                projection.getOpinionScientificName()
        );
        return new MyIdentificationOpinionResponse(
                projection.getOpinionId(),
                projection.getObservationId(),
                projection.getObservationInvisible(),
                projection.getObservationDeleted(),
                observationImageUrl,
                observationNames.speciesName(),
                observationNames.scientificName(),
                projection.getObserverNickname(),
                projection.getCapturedAt(),
                opinionNames.speciesName(),
                opinionNames.scientificName(),
                projection.getDescription(),
                projection.getCreatedAt(),
                projection.getUpdatedAt(),
                !projection.getCreatedAt().equals(projection.getUpdatedAt())
        );
    }
}
