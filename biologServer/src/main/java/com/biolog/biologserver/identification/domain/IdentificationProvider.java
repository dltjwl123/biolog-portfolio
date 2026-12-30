package com.biolog.biologserver.identification.domain;

public enum IdentificationProvider {
    PLANTNET("plantnet");

    private final String apiValue;

    IdentificationProvider(String apiValue) {
        this.apiValue = apiValue;
    }

    public String getApiValue() {
        return apiValue;
    }
}
