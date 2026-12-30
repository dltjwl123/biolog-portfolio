package com.biolog.biologserver.communityidentification.dto;

import jakarta.validation.constraints.Positive;

import jakarta.validation.constraints.Size;

public record SaveCommunityIdentificationOpinionRequest(
        @Positive long taxonId,
        @Size(max = 500) String description
) {
}
