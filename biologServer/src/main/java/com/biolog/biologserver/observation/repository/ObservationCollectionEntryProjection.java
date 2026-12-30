package com.biolog.biologserver.observation.repository;


public interface ObservationCollectionEntryProjection {
    String getSpeciesName();
    String getKoreanName();
    String getEnglishName();
    String getScientificName();
    long getObservationCount();
    long getInvisibleObservationCount();
    Object getFirstObservedAt();
    Object getLastObservedAt();
    String getRepresentativePhotoKey();
}
