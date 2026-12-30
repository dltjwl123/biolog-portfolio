package com.biolog.biologserver.communityidentification.dto;

import java.util.List;

public record CommunityIdentificationOpinionsResponse(
        long totalOpinionCount,
        int speciesCount,
        List<CommunityIdentificationAggregateResponse> aggregates,
        List<CommunityIdentificationOpinionResponse> opinions,
        String nextCursor,
        CommunityIdentificationOpinionResponse myOpinion
) {
    public CommunityIdentificationOpinionsResponse {
        aggregates = List.copyOf(aggregates);
        opinions = List.copyOf(opinions);
    }
}
