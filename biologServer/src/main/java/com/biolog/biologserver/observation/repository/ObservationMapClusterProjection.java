package com.biolog.biologserver.observation.repository;


import java.time.Instant;

public interface ObservationMapClusterProjection {
    double getLatitude();

    double getLongitude();

    long getObservationCount();

    String getObservationId();

    String getKoreanName();

    String getEnglishName();

    String getScientificName();

    Instant getCapturedAt();

    Integer getOwnerId();

    Integer getUserSelectedLocation();

    Integer getObscured();
}
