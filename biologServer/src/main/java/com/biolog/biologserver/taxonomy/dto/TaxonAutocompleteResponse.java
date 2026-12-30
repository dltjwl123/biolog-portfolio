package com.biolog.biologserver.taxonomy.dto;

import java.util.List;

public record TaxonAutocompleteResponse(List<TaxonResponse> results) {
    public TaxonAutocompleteResponse {
        results = List.copyOf(results);
    }
}
