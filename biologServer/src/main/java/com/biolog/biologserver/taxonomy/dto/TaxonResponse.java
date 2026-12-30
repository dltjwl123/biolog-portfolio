package com.biolog.biologserver.taxonomy.dto;

import com.biolog.biologserver.taxonomy.domain.SpeciesNames;

public record TaxonResponse(
        long taxonId,
        String koreanName,
        String englishName,
        String scientificName,
        String speciesName
) {
    public static TaxonResponse from(long taxonId, SpeciesNames names) {
        return new TaxonResponse(
                taxonId,
                names.koreanName(),
                names.englishName(),
                names.scientificName(),
                names.speciesName()
        );
    }
}
