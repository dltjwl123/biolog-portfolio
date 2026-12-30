package com.biolog.biologserver.communityidentification.dto;

import com.biolog.biologserver.communityidentification.repository.CommunityIdentificationAggregateProjection;

import com.biolog.biologserver.taxonomy.domain.SpeciesNames;

public record CommunityIdentificationAggregateResponse(
        long taxonId,
        String koreanName,
        String englishName,
        String scientificName,
        String speciesName,
        long opinionCount,
        double percentage,
        boolean top
) {
    public static CommunityIdentificationAggregateResponse from(
            CommunityIdentificationAggregateProjection projection,
            long totalCount,
            boolean top
    ) {
        SpeciesNames names = SpeciesNames.of(
                projection.getKoreanName(),
                projection.getEnglishName(),
                projection.getScientificName()
        );
        return new CommunityIdentificationAggregateResponse(
                projection.getTaxonId(),
                names.koreanName(),
                names.englishName(),
                names.scientificName(),
                names.speciesName(),
                projection.getOpinionCount(),
                totalCount == 0 ? 0 : (double) projection.getOpinionCount() / totalCount,
                top
        );
    }
}
