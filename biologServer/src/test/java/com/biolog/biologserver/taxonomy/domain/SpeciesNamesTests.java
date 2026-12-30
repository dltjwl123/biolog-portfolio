package com.biolog.biologserver.taxonomy.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SpeciesNamesTests {
    @Test
    void choosesKoreanThenEnglishThenScientificName() {
        assertEquals(
                "단풍나무",
                SpeciesNames.of(" 단풍나무 ", "Japanese maple", "Acer palmatum")
                        .speciesName()
        );
        assertEquals(
                "Japanese maple",
                SpeciesNames.of(" ", " Japanese maple ", "Acer palmatum")
                        .speciesName()
        );
        SpeciesNames scientificOnly = SpeciesNames.of(null, null, " Acer palmatum ");
        assertEquals("Acer palmatum", scientificOnly.speciesName());
        assertNull(scientificOnly.koreanName());
        assertNull(scientificOnly.englishName());
    }
}
