package com.biolog.biologserver.observation.repository;

public interface RecentObservationProjection {
    Object getObservationId();

    String getKoreanName();

    String getEnglishName();

    String getScientificName();

    Object getCapturedAt();

    Integer getObserverId();

    String getObserverNickname();

    String getPhotoKey();
}
