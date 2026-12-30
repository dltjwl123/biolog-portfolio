package com.biolog.biologserver.communityidentification.repository;

import java.time.Instant;

import java.util.UUID;

public interface MyIdentificationOpinionProjection {
    UUID getOpinionId();
    UUID getObservationId();
    boolean getObservationInvisible();
    boolean getObservationDeleted();
    String getObservationPhotoKey();
    String getObservationKoreanName();
    String getObservationEnglishName();
    String getObservationScientificName();
    String getObserverNickname();
    Instant getCapturedAt();
    String getOpinionKoreanName();
    String getOpinionEnglishName();
    String getOpinionScientificName();
    String getDescription();
    Instant getCreatedAt();
    Instant getUpdatedAt();
}
