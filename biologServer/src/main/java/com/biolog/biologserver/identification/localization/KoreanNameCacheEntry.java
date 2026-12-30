package com.biolog.biologserver.identification.localization;

public record KoreanNameCacheEntry(
        Status status,
        String koreanName,
        Long inaturalistTaxonId
) {
    public KoreanNameCacheEntry {
        if (status == null) {
            throw new IllegalArgumentException("status must not be null");
        }
        if (status == Status.FOUND && (koreanName == null || koreanName.isBlank())) {
            throw new IllegalArgumentException("A found cache entry requires a Korean name");
        }
        if (status == Status.NOT_FOUND && (koreanName != null || inaturalistTaxonId != null)) {
            throw new IllegalArgumentException("A not-found cache entry must not contain taxon data");
        }
    }

    public static KoreanNameCacheEntry found(String koreanName, long inaturalistTaxonId) {
        return new KoreanNameCacheEntry(Status.FOUND, koreanName, inaturalistTaxonId);
    }

    public static KoreanNameCacheEntry notFound() {
        return new KoreanNameCacheEntry(Status.NOT_FOUND, null, null);
    }

    public enum Status {
        FOUND,
        NOT_FOUND
    }
}
