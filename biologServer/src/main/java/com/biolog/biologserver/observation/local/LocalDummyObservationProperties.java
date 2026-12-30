package com.biolog.biologserver.observation.local;


import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.local-dummy-data")
public record LocalDummyObservationProperties(
        @Min(1) @Max(5_000_000) int observationCount
) {
}
