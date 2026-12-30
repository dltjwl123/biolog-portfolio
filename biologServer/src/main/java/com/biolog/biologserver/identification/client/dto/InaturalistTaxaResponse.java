package com.biolog.biologserver.identification.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record InaturalistTaxaResponse(List<Taxon> results) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Taxon(
            long id,
            String name,
            String rank,
            @JsonProperty("is_active") Boolean active,
            @JsonProperty("preferred_common_name") String preferredCommonName,
            @JsonProperty("matched_term") String matchedTerm,
            @JsonProperty("ancestor_ids") List<Long> ancestorIds
    ) {
    }
}
