package com.biolog.biologserver.taxonomy.controller;

import com.biolog.biologserver.taxonomy.dto.TaxonAutocompleteResponse;
import com.biolog.biologserver.taxonomy.service.TaxonService;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

@RestController
@RequestMapping("/api/taxa")
public class TaxonController {
    private final TaxonService taxonService;

    public TaxonController(TaxonService taxonService) {
        this.taxonService = taxonService;
    }

    @GetMapping("/autocomplete")
    public ResponseEntity<TaxonAutocompleteResponse> autocomplete(
            @RequestParam(required = false) String q
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
                .body(taxonService.autocomplete(q));
    }
}
