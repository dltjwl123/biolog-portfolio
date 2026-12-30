package com.biolog.biologserver.communityidentification.dto;

import com.biolog.biologserver.communityidentification.domain.CommunityIdentificationOpinion;
import com.biolog.biologserver.taxonomy.domain.SpeciesNames;

import java.time.Instant;
import java.util.UUID;

public record CommunityIdentificationOpinionResponse(
        UUID opinionId,
        long taxonId,
        String koreanName,
        String englishName,
        String scientificName,
        String speciesName,
        String description,
        Integer identifierId,
        String identifierNickname,
        String identifierThumbnailUrl,
        boolean mine,
        Instant createdAt,
        Instant updatedAt,
        boolean edited
) {
    public static CommunityIdentificationOpinionResponse from(
            CommunityIdentificationOpinion opinion,
            Integer currentUserId,
            String identifierThumbnailUrl
    ) {
        SpeciesNames names = SpeciesNames.of(
                opinion.getKoreanName(),
                opinion.getEnglishName(),
                opinion.getScientificName()
        );
        return new CommunityIdentificationOpinionResponse(
                opinion.getId(),
                opinion.getTaxonId(),
                names.koreanName(),
                names.englishName(),
                names.scientificName(),
                names.speciesName(),
                opinion.getDescription(),
                opinion.getUser().getId(),
                opinion.getUser().getPublicNickname(),
                identifierThumbnailUrl,
                opinion.getUser().getId().equals(currentUserId),
                opinion.getCreatedAt(),
                opinion.getUpdatedAt(),
                !opinion.getCreatedAt().equals(opinion.getUpdatedAt())
        );
    }
}
