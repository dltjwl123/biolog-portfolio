package com.biolog.biologserver.observation.dto;

import com.biolog.biologserver.identification.domain.PlantOrgan;


public record ObservationDetailPhotoResponse(
        int imageIndex,
        String imageUrl,
        PlantOrgan organ
) {
}
