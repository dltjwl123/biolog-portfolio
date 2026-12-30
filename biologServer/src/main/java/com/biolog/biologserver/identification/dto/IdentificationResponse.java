package com.biolog.biologserver.identification.dto;

import com.biolog.biologserver.identification.domain.PlantOrgan;

import java.util.List;
import java.util.UUID;

public record IdentificationResponse(
        UUID identificationId,
        String saveToken,
        String bestMatch,
        String bestMatchWithoutAuthor,
        String bestMatchKoreanName,
        String bestMatchEnglishName,
        String bestMatchSpeciesName,
        List<Candidate> candidates,
        List<PredictedOrgan> predictedOrgans,
        Integer remainingRequests
) {
    public record Candidate(
            String scientificName,
            String scientificNameWithoutAuthor,
            String koreanName,
            String englishName,
            String speciesName,
            List<String> commonNames,
            double score,
            List<CandidateImage> images
    ) {
        public Candidate {
            images = images == null ? List.of() : List.copyOf(images);
        }

        public Candidate(String scientificName, String scientificNameWithoutAuthor, String koreanName,
                         String englishName, String speciesName, List<String> commonNames, double score) {
            this(scientificName, scientificNameWithoutAuthor, koreanName, englishName, speciesName,
                    commonNames, score, List.of());
        }

        public Candidate withoutImages() {
            return new Candidate(scientificName, scientificNameWithoutAuthor, koreanName,
                    englishName, speciesName, commonNames, score);
        }
    }

    public record CandidateImage(String thumbnailUrl, String imageUrl, String author,
                                 String license, String citation) {
    }

    public record PredictedOrgan(int imageIndex, PlantOrgan organ, double score) {
    }
}
