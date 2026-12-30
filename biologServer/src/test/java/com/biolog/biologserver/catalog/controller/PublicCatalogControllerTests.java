package com.biolog.biologserver.catalog.controller;

import com.biolog.biologserver.catalog.dto.PublicCatalogResponse;
import com.biolog.biologserver.catalog.dto.PublicCatalogSpeciesResponse;
import com.biolog.biologserver.catalog.service.PublicCatalogService;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PublicCatalogControllerTests {
    @Test
    void returnsPubliclyCacheableCatalogResponse() {
        PublicCatalogService service = mock(PublicCatalogService.class);
        PublicCatalogResponse catalog = new PublicCatalogResponse(List.of(), null);
        when(service.findCatalog(5, null, "개")).thenReturn(catalog);
        PublicCatalogController controller = new PublicCatalogController(service);

        ResponseEntity<PublicCatalogResponse> response = controller.findCatalog(5, null, "개");

        assertEquals(catalog, response.getBody());
        assertTrue(response.getHeaders().getCacheControl().contains("max-age=30"));
        assertTrue(response.getHeaders().getCacheControl().contains("public"));
        verify(service).findCatalog(5, null, "개");
    }

    @Test
    void returnsPubliclyCacheableSpeciesResponse() {
        PublicCatalogService service = mock(PublicCatalogService.class);
        PublicCatalogSpeciesResponse species = new PublicCatalogSpeciesResponse(
                "민들레",
                "Common dandelion",
                "민들레",
                "Taraxacum officinale",
                2,
                Instant.parse("2026-08-01T01:00:00Z"),
                Instant.parse("2026-08-03T01:00:00Z"),
                null,
                List.of(),
                null
        );
        when(service.findSpecies("Taraxacum officinale", null)).thenReturn(species);
        PublicCatalogController controller = new PublicCatalogController(service);

        ResponseEntity<PublicCatalogSpeciesResponse> response = controller.findSpecies(
                "Taraxacum officinale",
                null
        );

        assertEquals(species, response.getBody());
        assertTrue(response.getHeaders().getCacheControl().contains("max-age=30"));
        assertTrue(response.getHeaders().getCacheControl().contains("public"));
        verify(service).findSpecies("Taraxacum officinale", null);
    }
}
