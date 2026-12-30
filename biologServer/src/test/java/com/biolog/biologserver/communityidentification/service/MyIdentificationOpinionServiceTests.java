package com.biolog.biologserver.communityidentification.service;

import com.biolog.biologserver.communityidentification.dto.MyIdentificationOpinionResponse;
import com.biolog.biologserver.communityidentification.dto.MyIdentificationOpinionsPreview;
import com.biolog.biologserver.communityidentification.dto.MyIdentificationOpinionsResponse;
import com.biolog.biologserver.communityidentification.repository.CommunityIdentificationOpinionRepository;
import com.biolog.biologserver.communityidentification.repository.MyIdentificationOpinionProjection;
import com.biolog.biologserver.storage.service.ObservationImageStorage;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MyIdentificationOpinionServiceTests {
    @Test
    void returnsLatestTwentyWithObservationAndOpinionDetails() {
        Fixtures fixtures = new Fixtures();
        List<MyIdentificationOpinionProjection> opinions = new ArrayList<>();
        for (int index = 0; index < 21; index++) {
            opinions.add(opinion(index));
        }
        when(fixtures.repository.findMinePage(
                eq(7), eq(9), eq(false), isNull(), isNull(), any(Pageable.class)
        ))
                .thenReturn(opinions);
        when(fixtures.imageStorage.createSavedImageReadUrl("development/observations/photo-0.jpg"))
                .thenReturn(URI.create("https://images.example/photo-0.jpg"));

        MyIdentificationOpinionsResponse response = fixtures.service.findByUserId(7, 9, null);

        assertEquals(20, response.entries().size());
        assertNotNull(response.nextCursor());
        MyIdentificationOpinionResponse first = response.entries().getFirst();
        assertEquals("https://images.example/photo-0.jpg", first.observationImageUrl());
        assertEquals("관찰 식물 0", first.observationSpeciesName());
        assertEquals("내 의견 식물 0", first.opinionSpeciesName());
        assertEquals("판단 근거 0", first.description());
        assertEquals("관찰자 0", first.observerNickname());
        assertFalse(first.observationInvisible());
        assertFalse(first.observationDeleted());
    }

    @Test
    void cursorContinuesBeforeLastOpinion() {
        Fixtures fixtures = new Fixtures();
        List<MyIdentificationOpinionProjection> firstPage = new ArrayList<>();
        for (int index = 0; index < 21; index++) {
            firstPage.add(opinion(index));
        }
        when(fixtures.repository.findMinePage(
                eq(7), eq(9), eq(false), isNull(), isNull(), any(Pageable.class)
        ))
                .thenReturn(firstPage);
        when(fixtures.imageStorage.createSavedImageReadUrl("development/observations/photo-0.jpg"))
                .thenReturn(URI.create("https://images.example/photo-0.jpg"));
        MyIdentificationOpinionsResponse initial = fixtures.service.findByUserId(7, 9, null);
        MyIdentificationOpinionProjection lastVisible = firstPage.get(19);
        Instant lastCreatedAt = lastVisible.getCreatedAt();
        UUID lastOpinionId = lastVisible.getOpinionId();
        when(fixtures.repository.findMinePage(
                eq(7),
                eq(9),
                eq(true),
                eq(lastCreatedAt),
                eq(lastOpinionId),
                any(Pageable.class)
        )).thenReturn(List.of());

        MyIdentificationOpinionsResponse response = fixtures.service.findByUserId(
                7,
                9,
                initial.nextCursor()
        );

        assertEquals(List.of(), response.entries());
        assertNull(response.nextCursor());
        verify(fixtures.repository).findMinePage(
                eq(7),
                eq(9),
                eq(true),
                eq(lastCreatedAt),
                eq(lastOpinionId),
                any(Pageable.class)
        );
    }

    @Test
    void rejectsInvalidCursor() {
        Fixtures fixtures = new Fixtures();

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> fixtures.service.findByUserId(7, null, "invalid")
        );

        assertEquals(400, exception.getStatusCode().value());
    }

    @Test
    void returnsNoImageUrlWhenRepositoryHidesUnavailableObservationPhoto() {
        Fixtures fixtures = new Fixtures();
        MyIdentificationOpinionProjection projection = opinion(1);
        when(fixtures.repository.findMinePage(
                eq(7), eq(7), eq(false), isNull(), isNull(), any(Pageable.class)
        ))
                .thenReturn(List.of(projection));

        MyIdentificationOpinionsResponse response = fixtures.service.findByUserId(7, 7, null);

        assertNull(response.entries().getFirst().observationImageUrl());
        verifyNoInteractions(fixtures.imageStorage);
    }

    @Test
    void returnsLatestThreeAndTotalCountForPreview() {
        Fixtures fixtures = new Fixtures();
        List<MyIdentificationOpinionProjection> opinions = List.of(
                opinion(0),
                opinion(1),
                opinion(2)
        );
        when(fixtures.repository.findMinePage(
                eq(7), eq(7), eq(false), isNull(), isNull(), any(Pageable.class)
        ))
                .thenReturn(opinions);
        when(fixtures.repository.countByUserId(7)).thenReturn(9L);
        when(fixtures.imageStorage.createSavedImageReadUrl("development/observations/photo-0.jpg"))
                .thenReturn(URI.create("https://images.example/photo-0.jpg"));

        MyIdentificationOpinionsPreview response = fixtures.service
                .findPreviewByUserId(7, 7);

        assertEquals(9L, response.opinionCount());
        assertEquals(3, response.entries().size());
        assertEquals("https://images.example/photo-0.jpg",
                response.entries().getFirst().observationImageUrl());
        assertTrue(response.entries().get(1).observationInvisible());
        assertTrue(response.entries().get(2).observationDeleted());
    }

    private static MyIdentificationOpinionProjection opinion(int index) {
        MyIdentificationOpinionProjection projection =
                mock(MyIdentificationOpinionProjection.class);
        Instant createdAt = Instant.parse("2026-08-28T10:00:00Z").minusSeconds(index);
        UUID opinionId = new UUID(0, 100 - index);
        when(projection.getOpinionId()).thenReturn(opinionId);
        when(projection.getObservationId()).thenReturn(new UUID(1, index + 1));
        when(projection.getObservationInvisible()).thenReturn(index == 1);
        when(projection.getObservationDeleted()).thenReturn(index == 2);
        when(projection.getObservationPhotoKey())
                .thenReturn(index == 0 ? "development/observations/photo-0.jpg" : null);
        when(projection.getObservationKoreanName()).thenReturn("관찰 식물 " + index);
        when(projection.getObservationScientificName())
                .thenReturn("Observed species " + index);
        when(projection.getObserverNickname()).thenReturn("관찰자 " + index);
        when(projection.getCapturedAt()).thenReturn(createdAt.minusSeconds(600));
        when(projection.getOpinionKoreanName()).thenReturn("내 의견 식물 " + index);
        when(projection.getOpinionScientificName()).thenReturn("Opinion species " + index);
        when(projection.getDescription()).thenReturn("판단 근거 " + index);
        when(projection.getCreatedAt()).thenReturn(createdAt);
        when(projection.getUpdatedAt()).thenReturn(createdAt);
        return projection;
    }

    private static final class Fixtures {
        private final CommunityIdentificationOpinionRepository repository =
                mock(CommunityIdentificationOpinionRepository.class);
        private final ObservationImageStorage imageStorage =
                mock(ObservationImageStorage.class);
        private final MyIdentificationOpinionService service =
                new MyIdentificationOpinionService(repository, imageStorage);
    }
}
