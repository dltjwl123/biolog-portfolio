package com.biolog.biologserver.identification.client;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ScientificNameLookupTests {
    @ParameterizedTest
    @CsvSource({
            "Hydrangea spp., Hydrangea, genus",
            "Rosa sp., Rosa, genus",
            "Acer palmatum var. dissectum, Acer palmatum dissectum, variety",
            "Pinus nigra subsp. laricio, Pinus nigra laricio, subspecies",
            "Pinus nigra ssp laricio, Pinus nigra laricio, subspecies",
            "Fagus sylvatica f. purpurea, Fagus sylvatica purpurea, form",
            "Fagus sylvatica forma purpurea, Fagus sylvatica purpurea, form"
    })
    void translatesNotationToAQueryAndPreservesItsRank(String original, String query, String rank) {
        ScientificNameLookup lookup = ScientificNameLookup.from(original);
        assertEquals(query, lookup.query());
        assertEquals(rank, lookup.expectedRank());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Hydrangea cf. macrophylla", "Hydrangea aff. macrophylla",
            "Hydrangea sp. nov.", "Hydrangea macrophylla 'Blue Wave'", "Mentha × piperita",
            "Mentha aquatica × Mentha spicata", "Rosaceae", "Hydrangea macrophylla"})
    void retainsNotationWhoseRemovalCouldChangeTheIdentification(String original) {
        ScientificNameLookup lookup = ScientificNameLookup.from(original);
        assertEquals(original, lookup.query());
        assertNull(lookup.expectedRank());
    }

    @ParameterizedTest
    @ValueSource(strings = {" Hydrangea   spp. ", "Hydrangea\u00a0spp.", "Hydrangea\u202fspp.", "Hydrangea\tspp."})
    void normalizesUnicodeWhitespace(String original) {
        assertEquals(new ScientificNameLookup("Hydrangea", "genus"), ScientificNameLookup.from(original));
    }
}
