package com.biolog.biologserver.taxonomy.service;

import com.biolog.biologserver.identification.client.dto.InaturalistTaxaResponse;
import com.biolog.biologserver.identification.client.InaturalistClient;
import com.biolog.biologserver.identification.exception.InaturalistException;
import com.biolog.biologserver.identification.localization.InaturalistRequestGate;
import com.biolog.biologserver.taxonomy.domain.SpeciesNames;
import com.biolog.biologserver.taxonomy.dto.TaxonAutocompleteResponse;
import com.biolog.biologserver.taxonomy.dto.TaxonResponse;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.function.Supplier;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class TaxonService {
    private static final long PLANTAE_TAXON_ID = 47126L;
    private static final int RESULT_COUNT = 10;
    private static final int MIN_QUERY_LENGTH = 1;
    private static final int MAX_QUERY_LENGTH = 50;
    private static final Duration REQUEST_BUDGET = Duration.ofSeconds(5);

    private final InaturalistClient client;
    private final InaturalistRequestGate requestGate;
    private final Cache<String, List<TaxonResponse>> autocompleteCache;
    private final Cache<Long, TaxonResponse> taxonCache;

    @Autowired
    public TaxonService(InaturalistClient client, InaturalistRequestGate requestGate) {
        this(client, requestGate, Ticker.systemTicker());
    }

    TaxonService(InaturalistClient client, InaturalistRequestGate requestGate, Ticker ticker) {
        this.client = client;
        this.requestGate = requestGate;
        this.autocompleteCache = Caffeine.newBuilder()
                .maximumSize(2_000)
                .expireAfter(new TaxonAutocompleteCacheExpiry())
                .ticker(ticker)
                .build();
        this.taxonCache = Caffeine.newBuilder()
                .maximumSize(10_000)
                .ticker(ticker)
                .build();
    }

    public TaxonAutocompleteResponse autocomplete(String rawQuery) {
        String query = normalizeQuery(rawQuery);
        if (query.length() < MIN_QUERY_LENGTH) {
            return new TaxonAutocompleteResponse(List.of());
        }
        String cacheKey = query.toLowerCase(Locale.ROOT);
        List<TaxonResponse> cached = autocompleteCache.getIfPresent(cacheKey);
        if (cached != null) {
            return new TaxonAutocompleteResponse(cached);
        }

        long deadline = System.nanoTime() + REQUEST_BUDGET.toNanos();
        requirePermit(deadline);
        List<InaturalistTaxaResponse.Taxon> koreanResults = request(() ->
                client.autocomplete(query, "ko", RESULT_COUNT)
        ).stream().filter(TaxonService::isActivePlantSpecies).toList();
        if (koreanResults.isEmpty()) {
            autocompleteCache.put(cacheKey, List.of());
            return new TaxonAutocompleteResponse(List.of());
        }
        List<Long> ids = koreanResults.stream().map(InaturalistTaxaResponse.Taxon::id).toList();
        requirePermit(deadline);
        Map<Long, InaturalistTaxaResponse.Taxon> englishById = request(() ->
                client.findByIds(ids, "en")
        )
                .stream()
                .collect(java.util.stream.Collectors.toMap(
                        InaturalistTaxaResponse.Taxon::id,
                        taxon -> taxon,
                        (first, ignored) -> first,
                        LinkedHashMap::new
                ));
        List<TaxonResponse> results = koreanResults.stream()
                .map(korean -> createResponse(korean, englishById.get(korean.id())))
                .toList();
        results.forEach(result -> taxonCache.put(result.taxonId(), result));
        autocompleteCache.put(cacheKey, results);
        return new TaxonAutocompleteResponse(results);
    }

    public TaxonResponse requireActiveSpecies(long taxonId) {
        if (taxonId <= 0) {
            throw invalidTaxon();
        }
        TaxonResponse cached = taxonCache.getIfPresent(taxonId);
        if (cached != null) {
            return cached;
        }
        long deadline = System.nanoTime() + REQUEST_BUDGET.toNanos();
        requirePermit(deadline);
        InaturalistTaxaResponse.Taxon korean = request(() ->
                client.findByIds(List.of(taxonId), "ko")
        )
                .stream().findFirst().orElseThrow(TaxonService::invalidTaxon);
        requirePermit(deadline);
        InaturalistTaxaResponse.Taxon english = request(() ->
                client.findByIds(List.of(taxonId), "en")
        )
                .stream().findFirst().orElse(null);
        if (!isActivePlantSpecies(korean)) {
            throw invalidTaxon();
        }
        TaxonResponse response = createResponse(korean, english);
        taxonCache.put(taxonId, response);
        return response;
    }

    private TaxonResponse createResponse(
            InaturalistTaxaResponse.Taxon korean,
            InaturalistTaxaResponse.Taxon english
    ) {
        String englishName = english == null ? null : english.preferredCommonName();
        String koreanName = korean.preferredCommonName();
        if (koreanName != null && englishName != null
                && koreanName.trim().equalsIgnoreCase(englishName.trim())) {
            koreanName = null;
        }
        SpeciesNames names = SpeciesNames.of(koreanName, englishName, korean.name());
        return TaxonResponse.from(korean.id(), names);
    }

    private static boolean isActivePlantSpecies(InaturalistTaxaResponse.Taxon taxon) {
        return Boolean.TRUE.equals(taxon.active())
                && "species".equals(taxon.rank())
                && taxon.name() != null
                && taxon.ancestorIds() != null
                && taxon.ancestorIds().contains(PLANTAE_TAXON_ID);
    }

    private String normalizeQuery(String rawQuery) {
        if (rawQuery == null) {
            return "";
        }
        String query = rawQuery.trim().replaceAll("\\s+", " ");
        if (query.length() > MAX_QUERY_LENGTH) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "검색어는 50자 이하로 입력해 주세요."
            );
        }
        return query;
    }

    private void requirePermit(long deadline) {
        if (!requestGate.awaitPermit(deadline)) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "종 검색 요청이 많습니다. 잠시 후 다시 시도해 주세요."
            );
        }
    }

    private List<InaturalistTaxaResponse.Taxon> request(
            Supplier<List<InaturalistTaxaResponse.Taxon>> request
    ) {
        try {
            return request.get();
        } catch (InaturalistException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "종 정보를 확인하지 못했습니다. 잠시 후 다시 시도해 주세요.",
                    exception
            );
        }
    }

    private static ResponseStatusException invalidTaxon() {
        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "활성 상태인 식물 종을 선택해 주세요."
        );
    }
}
