package com.biolog.biologserver.taxonomy.domain;

public record SpeciesNames(
        String koreanName,
        String englishName,
        String scientificName,
        String speciesName
) {
    public static SpeciesNames of(
            String koreanName,
            String englishName,
            String scientificName
    ) {
        String normalizedKoreanName = normalize(koreanName);
        String normalizedEnglishName = normalize(englishName);
        String normalizedScientificName = requireName(scientificName);
        String speciesName = normalizedKoreanName != null
                ? normalizedKoreanName
                : normalizedEnglishName != null
                ? normalizedEnglishName
                : normalizedScientificName;
        return new SpeciesNames(
                normalizedKoreanName,
                normalizedEnglishName,
                normalizedScientificName,
                speciesName
        );
    }

    private static String normalize(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        return name.trim();
    }

    private static String requireName(String name) {
        String normalized = normalize(name);
        if (normalized == null) {
            throw new IllegalArgumentException("학명이 필요합니다.");
        }
        return normalized;
    }
}
