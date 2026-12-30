package com.biolog.biologserver.taxonomy.service;

import com.biolog.biologserver.identification.client.dto.InaturalistTaxaResponse;
import com.biolog.biologserver.identification.client.InaturalistClient;
import com.biolog.biologserver.identification.localization.InaturalistRequestGate;
import com.biolog.biologserver.taxonomy.dto.TaxonResponse;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class TaxonServiceTests {
    @Test
    void cachesEmptySearchWithoutConsumingAnEnglishLookupPermit() {
        InaturalistClient client = mock(InaturalistClient.class);
        InaturalistRequestGate gate = mock(InaturalistRequestGate.class);
        when(gate.awaitPermit(org.mockito.ArgumentMatchers.anyLong())).thenReturn(true, false);
        when(client.autocomplete("없음", "ko", 10)).thenReturn(List.of());
        TaxonService service = new TaxonService(client, gate);

        assertEquals(List.of(), service.autocomplete("없음").results());
        assertEquals(List.of(), service.autocomplete("없음").results());

        verify(gate, times(1)).awaitPermit(org.mockito.ArgumentMatchers.anyLong());
        verify(client, times(1)).autocomplete("없음", "ko", 10);
        verifyNoMoreInteractions(client, gate);
    }

    @Test
    void skipsEnglishLookupForResultsWithoutActivePlantSpecies() {
        InaturalistClient client = mock(InaturalistClient.class);
        InaturalistRequestGate gate = mock(InaturalistRequestGate.class);
        when(gate.awaitPermit(org.mockito.ArgumentMatchers.anyLong())).thenReturn(true, false);
        when(client.autocomplete("사람", "ko", 10)).thenReturn(List.of(
                taxon(1, "Homo sapiens", "사람", true, List.of(1L, 2L, 43584L)),
                taxon(2, "Acer old", "옛단풍", false)
        ));

        assertEquals(List.of(), new TaxonService(client, gate).autocomplete("사람").results());
        verify(gate, times(1)).awaitPermit(org.mockito.ArgumentMatchers.anyLong());
        verify(client).autocomplete("사람", "ko", 10);
        verifyNoMoreInteractions(client, gate);
    }

    @Test
    void searchesWithSingleCharacterQuery() {
        InaturalistClient client = mock(InaturalistClient.class);
        InaturalistRequestGate gate = mock(InaturalistRequestGate.class);
        when(gate.awaitPermit(org.mockito.ArgumentMatchers.anyLong())).thenReturn(true);
        when(client.autocomplete("단", "ko", 10)).thenReturn(List.of(
                taxon(123, "Acer palmatum", "단풍나무", true)
        ));
        when(client.findByIds(List.of(123L), "en")).thenReturn(List.of(
                taxon(123, "Acer palmatum", "Japanese maple", true)
        ));

        List<TaxonResponse> results = new TaxonService(client, gate)
                .autocomplete("단")
                .results();

        assertEquals(1, results.size());
        assertEquals(123, results.getFirst().taxonId());
        verify(client).autocomplete("단", "ko", 10);
    }

    @Test
    void enrichesKoreanAutocompleteWithEnglishNames() {
        InaturalistClient client = mock(InaturalistClient.class);
        InaturalistRequestGate gate = mock(InaturalistRequestGate.class);
        when(gate.awaitPermit(org.mockito.ArgumentMatchers.anyLong())).thenReturn(true);
        when(client.autocomplete("단풍", "ko", 10)).thenReturn(List.of(
                taxon(123, "Acer palmatum", "단풍나무", true)
        ));
        when(client.findByIds(List.of(123L), "en")).thenReturn(List.of(
                taxon(123, "Acer palmatum", "Japanese maple", true)
        ));

        TaxonResponse result = new TaxonService(client, gate)
                .autocomplete(" 단풍 ")
                .results()
                .getFirst();

        assertEquals("단풍나무", result.speciesName());
        assertEquals("Japanese maple", result.englishName());
        assertEquals("Acer palmatum", result.scientificName());
        verify(client).autocomplete("단풍", "ko", 10);
        verify(client).findByIds(List.of(123L), "en");
    }

    @Test
    void fallsBackFromEnglishToScientificName() {
        InaturalistClient client = mock(InaturalistClient.class);
        InaturalistRequestGate gate = mock(InaturalistRequestGate.class);
        when(gate.awaitPermit(org.mockito.ArgumentMatchers.anyLong())).thenReturn(true);
        when(client.autocomplete("maple", "ko", 10)).thenReturn(List.of(
                taxon(1, "Acer palmatum", null, true),
                taxon(2, "Acer pictum", null, true)
        ));
        when(client.findByIds(List.of(1L, 2L), "en")).thenReturn(List.of(
                taxon(1, "Acer palmatum", "Japanese maple", true),
                taxon(2, "Acer pictum", null, true)
        ));

        List<TaxonResponse> results = new TaxonService(client, gate)
                .autocomplete("maple")
                .results();

        assertEquals("Japanese maple", results.get(0).speciesName());
        assertEquals("Acer pictum", results.get(1).speciesName());
    }

    @Test
    void excludesNonPlantSpeciesFromAutocompleteResults() {
        InaturalistClient client = mock(InaturalistClient.class);
        InaturalistRequestGate gate = mock(InaturalistRequestGate.class);
        when(gate.awaitPermit(org.mockito.ArgumentMatchers.anyLong())).thenReturn(true);
        when(client.autocomplete("human", "ko", 10)).thenReturn(List.of(
                taxon(1, "Homo sapiens", "사람", true, List.of(1L, 2L, 43584L)),
                taxon(2, "Mandragora officinarum", null, true)
        ));
        when(client.findByIds(List.of(2L), "en")).thenReturn(List.of(
                taxon(2, "Mandragora officinarum", "mandrake", true)
        ));

        List<TaxonResponse> results = new TaxonService(client, gate)
                .autocomplete("human")
                .results();

        assertEquals(1, results.size());
        assertEquals(2, results.getFirst().taxonId());
        assertEquals("mandrake", results.getFirst().englishName());
        verify(client).findByIds(List.of(2L), "en");
    }

    @Test
    void rejectsInactiveTaxonSelectedByClient() {
        InaturalistClient client = mock(InaturalistClient.class);
        InaturalistRequestGate gate = mock(InaturalistRequestGate.class);
        when(gate.awaitPermit(org.mockito.ArgumentMatchers.anyLong())).thenReturn(true);
        when(client.findByIds(List.of(9L), "ko")).thenReturn(List.of(
                taxon(9, "Acer old", "옛단풍", false)
        ));

        assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> new TaxonService(client, gate).requireActiveSpecies(9)
        );
    }

    @Test
    void rejectsNonPlantSpeciesSelectedByClient() {
        InaturalistClient client = mock(InaturalistClient.class);
        InaturalistRequestGate gate = mock(InaturalistRequestGate.class);
        when(gate.awaitPermit(org.mockito.ArgumentMatchers.anyLong())).thenReturn(true);
        when(client.findByIds(List.of(9L), "ko")).thenReturn(List.of(
                taxon(9, "Homo sapiens", "사람", true, List.of(1L, 2L, 43584L))
        ));

        assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> new TaxonService(client, gate).requireActiveSpecies(9)
        );
    }

    @Test
    void acceptsKoreanEnglishAndScientificQueriesForSameTaxon() {
        InaturalistClient client = mock(InaturalistClient.class);
        InaturalistRequestGate gate = mock(InaturalistRequestGate.class);
        when(gate.awaitPermit(org.mockito.ArgumentMatchers.anyLong())).thenReturn(true);
        InaturalistTaxaResponse.Taxon korean =
                taxon(123, "Acer palmatum", "단풍나무", true);
        InaturalistTaxaResponse.Taxon english =
                taxon(123, "Acer palmatum", "Japanese maple", true);
        for (String query : List.of("단풍나무", "Japanese maple", "Acer palmatum")) {
            when(client.autocomplete(query, "ko", 10)).thenReturn(List.of(korean));
        }
        when(client.findByIds(List.of(123L), "en")).thenReturn(List.of(english));
        TaxonService service = new TaxonService(client, gate);

        for (String query : List.of("단풍나무", "Japanese maple", "Acer palmatum")) {
            assertEquals(123, service.autocomplete(query).results().getFirst().taxonId());
        }
    }

    private static InaturalistTaxaResponse.Taxon taxon(
            long id,
            String scientificName,
            String commonName,
            boolean active
    ) {
        return taxon(id, scientificName, commonName, active, List.of(47126L));
    }

    private static InaturalistTaxaResponse.Taxon taxon(
            long id,
            String scientificName,
            String commonName,
            boolean active,
            List<Long> ancestorIds
    ) {
        return new InaturalistTaxaResponse.Taxon(
                id,
                scientificName,
                "species",
                active,
                commonName,
                commonName,
                ancestorIds
        );
    }
}
