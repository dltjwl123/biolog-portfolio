package com.biolog.biologserver.identification.client;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Converts supported scientific-name notation to an iNaturalist lookup without changing source names. */
public record ScientificNameLookup(String query, String expectedRank) {
    private static final String NAME_PART = "[a-z][a-z-]*";
    private static final Pattern WHITESPACE = Pattern.compile("[\\p{javaWhitespace}\\p{Zs}]+");
    private static final Pattern UNSPECIFIED_GENUS = Pattern.compile(
            "^(" + NAME_PART + ") spp?\\.?$", Pattern.CASE_INSENSITIVE
    );
    private static final Pattern INFRASPECIFIC_NAME = Pattern.compile(
            "^(" + NAME_PART + " " + NAME_PART + ") (subsp|ssp|var|f|forma)\\.? ("
                    + NAME_PART + ")$", Pattern.CASE_INSENSITIVE
    );
    private static final Map<String, String> RANKS = Map.of(
            "subsp", "subspecies", "ssp", "subspecies", "var", "variety", "f", "form", "forma", "form"
    );

    public static ScientificNameLookup from(String scientificName) {
        String normalized = WHITESPACE.matcher(scientificName).replaceAll(" ").trim();
        Matcher unspecifiedGenus = UNSPECIFIED_GENUS.matcher(normalized);
        if (unspecifiedGenus.matches()) {
            return new ScientificNameLookup(unspecifiedGenus.group(1), "genus");
        }
        Matcher infraspecificName = INFRASPECIFIC_NAME.matcher(normalized);
        if (infraspecificName.matches()) {
            return new ScientificNameLookup(
                    infraspecificName.group(1) + " " + infraspecificName.group(3),
                    RANKS.get(infraspecificName.group(2).toLowerCase(Locale.ROOT))
            );
        }
        // Retain unrecognized notation, including uncertainty, hybrids and cultivars.
        return new ScientificNameLookup(normalized, null);
    }

    public String cacheKey() {
        return "ko:" + query.toLowerCase(Locale.ROOT) + ":" + (expectedRank == null ? "any" : expectedRank);
    }
}
