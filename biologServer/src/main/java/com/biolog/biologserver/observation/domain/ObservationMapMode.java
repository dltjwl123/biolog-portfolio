package com.biolog.biologserver.observation.domain;

import org.springframework.http.HttpStatus;

import org.springframework.web.server.ResponseStatusException;

public enum ObservationMapMode {
    CLUSTERS,
    OBSERVATIONS;

    public static ObservationMapMode from(String value) {
        return switch (value) {
            case "clusters" -> CLUSTERS;
            case "observations" -> OBSERVATIONS;
            default -> throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "지원하지 않는 지도 조회 모드입니다."
            );
        };
    }
}
