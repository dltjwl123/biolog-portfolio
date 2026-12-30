package com.biolog.biologserver.user.dto;

import com.biolog.biologserver.communityidentification.dto.MyIdentificationOpinionResponse;
import com.biolog.biologserver.communityidentification.dto.MyIdentificationOpinionsPreview;
import com.biolog.biologserver.observation.dto.ObservationCollectionEntryResponse;
import com.biolog.biologserver.observation.dto.ObservationCollectionPreview;

import java.util.List;

public record UserActivityPreviewResponse(
        int speciesCount,
        long observationCount,
        long invisibleObservationCount,
        List<ObservationCollectionEntryResponse> collectionEntries,
        long identificationOpinionCount,
        List<MyIdentificationOpinionResponse> identificationOpinions
) {
    public UserActivityPreviewResponse {
        collectionEntries = List.copyOf(collectionEntries);
        identificationOpinions = List.copyOf(identificationOpinions);
    }

    public static UserActivityPreviewResponse from(
            ObservationCollectionPreview collection,
            MyIdentificationOpinionsPreview opinions
    ) {
        return new UserActivityPreviewResponse(
                collection.speciesCount(),
                collection.observationCount(),
                collection.invisibleObservationCount(),
                collection.entries(),
                opinions.opinionCount(),
                opinions.entries()
        );
    }
}
