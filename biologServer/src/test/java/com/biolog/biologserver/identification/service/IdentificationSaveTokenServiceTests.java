package com.biolog.biologserver.identification.service;

import com.biolog.biologserver.auth.common.config.AuthProperties;
import com.biolog.biologserver.identification.domain.IdentificationProvider;
import com.biolog.biologserver.identification.domain.PlantOrgan;
import com.biolog.biologserver.identification.dto.IdentificationResponse;
import com.biolog.biologserver.identification.dto.PendingIdentification;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class IdentificationSaveTokenServiceTests {
    private final IdentificationSaveTokenService service = new IdentificationSaveTokenService(
            new ObjectMapper(),
            new AuthProperties("test-secret-at-least-long-enough")
    );

    @Test
    void roundTripsPendingIdentificationForExpectedUser() {
        PendingIdentification pending = pendingIdentification();

        String token = service.create(pending, 60);

        PendingIdentification verified = service.verify(token, 7);
        assertEquals(pending.identificationId(), verified.identificationId());
        assertEquals("Acer palmatum", verified.candidates().getFirst().scientificNameWithoutAuthor());
        assertEquals("pending/7/photo.jpg", verified.photos().getFirst().pendingKey());
        assertEquals(IdentificationProvider.PLANTNET, verified.provider());
        assertEquals("2026-08-01", verified.modelVersion());
    }

    @Test
    void rejectsTamperingAndDifferentUser() {
        String token = service.create(pendingIdentification(), 60);

        assertThrows(ResponseStatusException.class, () -> service.verify(token + "x", 7));
        assertThrows(ResponseStatusException.class, () -> service.verify(token, 8));
    }

    private PendingIdentification pendingIdentification() {
        return new PendingIdentification(
                UUID.randomUUID(),
                7,
                IdentificationProvider.PLANTNET,
                "2026-08-01",
                List.of(new IdentificationResponse.Candidate(
                        "Acer palmatum Thunb.",
                        "Acer palmatum",
                        "단풍나무",
                        "Japanese maple",
                        "단풍나무",
                        List.of("Japanese maple"),
                        0.91
                )),
                List.of(new PendingIdentification.Photo(
                        0, "pending/7/photo.jpg", PlantOrgan.LEAF, 1200, 900, 4_000_000, 450_000
                )),
                37.0,
                127.0,
                10.0,
                Instant.parse("2026-08-14T05:00:00Z").toEpochMilli(),
                Instant.parse("2026-08-14T04:59:55Z").toEpochMilli()
        );
    }
}
