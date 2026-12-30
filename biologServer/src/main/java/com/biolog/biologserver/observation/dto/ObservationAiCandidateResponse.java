package com.biolog.biologserver.observation.dto;


import com.biolog.biologserver.observation.domain.ObservationCandidate;

import com.biolog.biologserver.taxonomy.domain.SpeciesNames;

public record ObservationAiCandidateResponse(
        int candidateIndex,
        String speciesName,
        String koreanName,
        String englishName,
        String scientificName,
        double confidence
) {
    public static ObservationAiCandidateResponse from(ObservationCandidate candidate) {
        String koreanName = candidate.getKoreanName();
        String scientificName = candidate.getScientificNameWithoutAuthor();
        String englishName = candidate.getEnglishName();
        String speciesName = com.biolog.biologserver.taxonomy.domain.SpeciesNames.of(
                koreanName,
                englishName,
                scientificName
        ).speciesName();
        return new ObservationAiCandidateResponse(
                candidate.getCandidateIndex(),
                speciesName,
                koreanName,
                englishName,
                scientificName,
                candidate.getScore()
        );
    }
}
