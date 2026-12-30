package com.biolog.biologserver.identification.domain;

import com.fasterxml.jackson.annotation.JsonValue;

public enum PlantOrgan {
    AUTO("auto"),
    LEAF("leaf"),
    FLOWER("flower"),
    FRUIT("fruit"),
    BARK("bark");

    private final String apiValue;

    PlantOrgan(String apiValue) {
        this.apiValue = apiValue;
    }

    @JsonValue
    public String apiValue() {
        return apiValue;
    }

    public static PlantOrgan fromApiValue(String value) {
        if (value == null) {
            return AUTO;
        }
        for (PlantOrgan organ : values()) {
            if (organ.apiValue.equalsIgnoreCase(value)) {
                return organ;
            }
        }
        return AUTO;
    }
}
