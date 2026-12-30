package com.biolog.biologserver.observation.repository;


public interface ObservationCollectionObservationProjection {
    Object getObservationId();
    Object getCapturedAt();
    String getPhotoKey();
    boolean getIsInvisible();
}
