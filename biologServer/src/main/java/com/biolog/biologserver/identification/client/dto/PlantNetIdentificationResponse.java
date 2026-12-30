package com.biolog.biologserver.identification.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PlantNetIdentificationResponse(
        String version,
        String bestMatch,
        List<Result> results,
        List<PredictedOrgan> predictedOrgans,
        Integer remainingIdentificationRequests
) {
    public PlantNetIdentificationResponse(
            String bestMatch,
            List<Result> results,
            List<PredictedOrgan> predictedOrgans,
            Integer remainingIdentificationRequests
    ) {
        this(null, bestMatch, results, predictedOrgans, remainingIdentificationRequests);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Result(double score, Species species, List<RelatedImage> images) {
        public Result(double score, Species species) {
            this(score, species, List.of());
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RelatedImage(String organ, String author, String license, String citation, ImageUrls url) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ImageUrls(
            @JsonProperty("o") String originalUrl,
            @JsonProperty("m") String mediumUrl,
            @JsonProperty("s") String smallUrl
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Species(
            String scientificName,
            String scientificNameWithoutAuthor,
            List<String> commonNames
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PredictedOrgan(String organ, double score) {
    }
}
