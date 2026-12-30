package com.biolog.biologserver.observation.domain;

import com.biolog.biologserver.identification.domain.IdentificationProvider;
import com.biolog.biologserver.identification.dto.IdentificationResponse;
import com.biolog.biologserver.identification.dto.PendingIdentification;
import com.biolog.biologserver.observation.repository.ObservationRepository;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class ObservationEntityIntegrationTests {
    @Autowired
    private ObservationRepository observationRepository;

    @Autowired
    private UserRepository userRepository;

    @AfterEach
    void cleanUp() {
        observationRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void tracksCreationVisibilityUpdateAndSoftDeletionTimes() throws InterruptedException {
        User owner = userRepository.saveAndFlush(
                User.emailUser("observation-time@example.com", "hashed-password", "time-owner")
        );
        Observation observation = observationRepository.saveAndFlush(
                observation(owner)
        );

        assertEquals(observation.getCreatedAt(), observation.getUpdatedAt());
        Instant createdUpdatedAt = observation.getUpdatedAt();

        Thread.sleep(2);
        observation.updateVisibility(true);
        observation = observationRepository.saveAndFlush(observation);

        assertTrue(observation.getUpdatedAt().isAfter(createdUpdatedAt));
        Instant visibilityUpdatedAt = observation.getUpdatedAt();

        Thread.sleep(2);
        observation.delete();
        observation = observationRepository.saveAndFlush(observation);

        assertTrue(observation.getUpdatedAt().isAfter(visibilityUpdatedAt));
        Instant deletedAt = observation.getDeletedAt();
        Instant deletionUpdatedAt = observation.getUpdatedAt();

        observation.delete();
        observationRepository.flush();

        assertEquals(deletedAt, observation.getDeletedAt());
        assertEquals(deletionUpdatedAt, observation.getUpdatedAt());
    }

    @Test
    void reusesFirstObscuredLocationAcrossVisibilityChanges() {
        User owner = userRepository.saveAndFlush(
                User.emailUser("obscured-location@example.com", "hashed-password", "location-owner")
        );
        Observation observation = observation(owner);
        ObscuredLocationGenerator.Location first =
                new ObscuredLocationGenerator.Location(37.51, 127.01);

        observation.updateVisibility(ObservationVisibility.OBSCURED, first);
        observation.updateVisibility(ObservationVisibility.PUBLIC, null);
        observation.updateVisibility(ObservationVisibility.PRIVATE, null);
        observation.updateVisibility(
                ObservationVisibility.OBSCURED,
                new ObscuredLocationGenerator.Location(38.0, 128.0)
        );

        assertTrue(observation.isObscured());
        assertFalse(observation.isInvisible());
        assertEquals(37.51, observation.getObscuredLatitude());
        assertEquals(127.01, observation.getObscuredLongitude());
        assertEquals(37.5, observation.getLatitude());
        assertEquals(127.0, observation.getLongitude());
    }

    private Observation observation(User owner) {
        UUID identificationId = UUID.randomUUID();
        PendingIdentification pending = new PendingIdentification(
                identificationId,
                owner.getId(),
                IdentificationProvider.PLANTNET,
                "2026-08-01",
                List.of(new IdentificationResponse.Candidate(
                        "Acer palmatum Thunb.",
                        "Acer palmatum",
                        "단풍나무",
                        "Japanese maple",
                        "단풍나무",
                        List.of(),
                        0.91
                )),
                List.of(),
                37.5,
                127.0,
                5.0,
                1_000,
                900
        );
        return Observation.create(
                UUID.randomUUID(),
                owner,
                identificationId.toString(),
                pending,
                0,
                List.of(),
                false
        );
    }
}
