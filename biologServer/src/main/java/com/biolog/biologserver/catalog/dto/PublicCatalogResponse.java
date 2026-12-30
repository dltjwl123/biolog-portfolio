package com.biolog.biologserver.catalog.dto;

import java.util.List;

public record PublicCatalogResponse(
        List<PublicCatalogEntryResponse> entries,
        String nextCursor
) {
    public PublicCatalogResponse {
        entries = List.copyOf(entries);
    }
}
