package com.biolog.biologserver.catalog.controller;

import com.biolog.biologserver.catalog.dto.PublicCatalogResponse;
import com.biolog.biologserver.catalog.dto.PublicCatalogSpeciesResponse;
import com.biolog.biologserver.catalog.service.PublicCatalogService;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

@RestController
@RequestMapping("/api/catalog")
public class PublicCatalogController {
    private static final CacheControl PUBLIC_CACHE = CacheControl
            .maxAge(Duration.ofSeconds(30))
            .cachePublic();

    private final PublicCatalogService service;

    public PublicCatalogController(PublicCatalogService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<PublicCatalogResponse> findCatalog(
            @RequestParam(defaultValue = "20") int limit,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "") String searchName
    ) {
        return ResponseEntity.ok()
                .cacheControl(PUBLIC_CACHE)
                .body(service.findCatalog(limit, cursor, searchName));
    }

    @GetMapping("/species")
    public ResponseEntity<PublicCatalogSpeciesResponse> findSpecies(
            @RequestParam String scientificName,
            @RequestParam(required = false) String cursor
    ) {
        return ResponseEntity.ok()
                .cacheControl(PUBLIC_CACHE)
                .body(service.findSpecies(scientificName, cursor));
    }
}
