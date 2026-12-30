package com.biolog.biologserver.communityidentification.repository;

public interface CommunityIdentificationAggregateProjection {
    long getTaxonId();
    String getKoreanName();
    String getEnglishName();
    String getScientificName();
    long getOpinionCount();
}
