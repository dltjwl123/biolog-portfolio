package com.biolog.biologserver.observation.domain;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;

public enum ObservationVisibility {
    PUBLIC,
    OBSCURED,
    PRIVATE;

    public static ObservationVisibility from(String value, Boolean legacyInvisible) {
        if (value == null || value.isBlank()) {
            return Boolean.TRUE.equals(legacyInvisible) ? PRIVATE : PUBLIC;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "공개 설정은 public, obscured, private 중 하나여야 합니다."
            );
        }
    }

    public String apiValue() {
        return name().toLowerCase(Locale.ROOT);
    }
}
