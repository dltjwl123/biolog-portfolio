package com.biolog.biologserver.observation.repository;


public interface ObservationCollectionTotalsProjection {
    long getSpeciesCount();
    long getObservationCount();
    long getInvisibleObservationCount();
}
