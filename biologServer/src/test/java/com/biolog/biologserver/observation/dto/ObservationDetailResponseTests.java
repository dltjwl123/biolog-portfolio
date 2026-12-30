package com.biolog.biologserver.observation.dto;

import com.biolog.biologserver.identification.domain.IdentificationProvider;
import com.biolog.biologserver.identification.dto.IdentificationResponse;
import com.biolog.biologserver.identification.dto.PendingIdentification;
import com.biolog.biologserver.observation.domain.Observation;
import com.biolog.biologserver.observation.domain.ObservationVisibility;
import com.biolog.biologserver.observation.domain.ObscuredLocationGenerator;
import com.biolog.biologserver.user.domain.User;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ObservationDetailResponseTests {
    @Test
    void returnsExactLocationToOwnerAndObscuredLocationToOthers() {
        User owner = mock(User.class);
        when(owner.getId()).thenReturn(7);
        when(owner.getNickname()).thenReturn("관찰자");
        Observation observation = observation(owner);

        ObservationDetailResponse ownerDetail = detail(observation, 7);
        ObservationDetailResponse otherDetail = detail(observation, 8);
        ObservationDetailResponse guestDetail = detail(observation, null);

        assertEquals(37.5, ownerDetail.latitude());
        assertEquals(127.0, ownerDetail.longitude());
        assertEquals(37.51, otherDetail.latitude());
        assertEquals(127.01, otherDetail.longitude());
        assertEquals(37.51, guestDetail.latitude());
        assertEquals(127.01, guestDetail.longitude());
        assertEquals("obscured", ownerDetail.visibility());
        assertEquals("obscured", otherDetail.visibility());
    }

    private ObservationDetailResponse detail(Observation observation, Integer currentUserId) {
        return ObservationDetailResponse.from(
                observation,
                currentUserId,
                null,
                List.of(),
                null
        );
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
                ObservationVisibility.OBSCURED,
                new ObscuredLocationGenerator.Location(37.51, 127.01)
        );
    }
}
