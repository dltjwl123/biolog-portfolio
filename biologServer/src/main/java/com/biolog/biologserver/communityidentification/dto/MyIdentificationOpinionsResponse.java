package com.biolog.biologserver.communityidentification.dto;

import java.util.List;

public record MyIdentificationOpinionsResponse(
        List<MyIdentificationOpinionResponse> entries,
        String nextCursor
) {
    public MyIdentificationOpinionsResponse {
        entries = List.copyOf(entries);
    }
}
