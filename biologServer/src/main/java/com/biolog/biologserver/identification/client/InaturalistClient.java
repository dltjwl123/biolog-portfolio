package com.biolog.biologserver.identification.client;

import com.biolog.biologserver.identification.client.dto.InaturalistTaxaResponse;
import com.biolog.biologserver.identification.exception.InaturalistException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Component
public class InaturalistClient {
    private static final long PLANTAE_TAXON_ID = 47126L;

    private final RestClient restClient;

    public InaturalistClient(@Qualifier("inaturalistRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    public Optional<KoreanNameResult> findKoreanName(String scientificName) {
        ScientificNameLookup lookup = ScientificNameLookup.from(scientificName);
        try {
            InaturalistTaxaResponse response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/v1/taxa")
                            .queryParam("q", lookup.query())
                            .queryParam("locale", "ko")
                            .queryParam("per_page", 10)
                            .build())
                    .retrieve()
                    .body(InaturalistTaxaResponse.class);

            if (response == null) {
                throw new InaturalistException("iNaturalist API returned an empty response.");
            }

            List<InaturalistTaxaResponse.Taxon> results =
                    response.results() == null ? List.of() : response.results();
            return results.stream()
                    .filter(taxon -> taxon.name() != null
                            && ScientificNameLookup.from(taxon.name()).query().equalsIgnoreCase(lookup.query()))
                    .filter(taxon -> lookup.expectedRank() == null
                            || lookup.expectedRank().equals(taxon.rank()))
                    .sorted(Comparator.comparing(taxon -> !"species".equals(taxon.rank())))
                    .findFirst()
                    .filter(taxon -> taxon.preferredCommonName() != null
                            && !taxon.preferredCommonName().isBlank())
                    .map(taxon -> new KoreanNameResult(
                            taxon.id(),
                            taxon.preferredCommonName().trim()
                    ));
        } catch (InaturalistException exception) {
            throw exception;
        } catch (RestClientException exception) {
            throw new InaturalistException("Failed to query the iNaturalist API.", exception);
        }
    }

    public List<InaturalistTaxaResponse.Taxon> autocomplete(
            String query,
            String locale,
            int resultCount
    ) {
        return requestTaxa(uriBuilder -> uriBuilder
                .path("/v1/taxa/autocomplete")
                .queryParam("q", query)
                .queryParam("rank", "species")
                .queryParam("is_active", true)
                .queryParam("taxon_id", PLANTAE_TAXON_ID)
                .queryParam("locale", locale)
                .queryParam("per_page", resultCount)
                .build());
    }

    public List<InaturalistTaxaResponse.Taxon> findByIds(
            List<Long> taxonIds,
            String locale
    ) {
        if (taxonIds.isEmpty()) {
            return List.of();
        }
        String ids = taxonIds.stream()
                .map(String::valueOf)
                .collect(Collectors.joining(","));
        return requestTaxa(uriBuilder -> uriBuilder
                .path("/v1/taxa/{ids}")
                .queryParam("locale", locale)
                .build(ids));
    }

    private List<InaturalistTaxaResponse.Taxon> requestTaxa(
            java.util.function.Function<org.springframework.web.util.UriBuilder, java.net.URI> uriFunction
    ) {
        try {
            InaturalistTaxaResponse response = restClient.get()
                    .uri(uriFunction)
                    .retrieve()
                    .body(InaturalistTaxaResponse.class);
            if (response == null) {
                throw new InaturalistException("iNaturalist API returned an empty response.");
            }
            return response.results() == null ? List.of() : List.copyOf(response.results());
        } catch (InaturalistException exception) {
            throw exception;
        } catch (RestClientException exception) {
            throw new InaturalistException("Failed to query the iNaturalist API.", exception);
        }
    }

    public record KoreanNameResult(long taxonId, String koreanName) {
    }
}
