package com.biolog.biologserver.communityidentification.dto;

import java.util.List;

public record MyIdentificationOpinionsPreview(
        long opinionCount,
        List<MyIdentificationOpinionResponse> entries
) {
    public MyIdentificationOpinionsPreview {
        entries = List.copyOf(entries);
    }
}
