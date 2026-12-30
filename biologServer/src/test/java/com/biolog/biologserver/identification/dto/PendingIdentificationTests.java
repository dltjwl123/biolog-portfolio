package com.biolog.biologserver.identification.dto;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PendingIdentificationTests {
    @Test
    void appliesCustomLocationToAlbumIdentification() {
        PendingIdentification pending = new PendingIdentification(
                UUID.randomUUID(),
                7,
                null,
                null,
                List.of(),
                List.of(),
                0.0,
                0.0,
                0.0,
                1_000,
                1_000,
                true
        );

        PendingIdentification located = pending.withCustomLocation(37.5665, 126.9780);

        assertTrue(pending.requiresUserSelectedLocation());
        assertTrue(located.requiresUserSelectedLocation());
        assertEquals(37.5665, located.latitude());
        assertEquals(126.9780, located.longitude());
        assertEquals(located.capturedAtEpochMillis(), located.locationMeasuredAtEpochMillis());
    }
}
