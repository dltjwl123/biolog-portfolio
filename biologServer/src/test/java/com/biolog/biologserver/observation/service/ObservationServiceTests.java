package com.biolog.biologserver.observation.service;

import com.biolog.biologserver.catalog.service.PublicCatalogService;
import com.biolog.biologserver.challenge.dto.ChallengeAwareResponse;
import com.biolog.biologserver.challenge.dto.ChallengeUpdates;
import com.biolog.biologserver.challenge.service.ChallengeService;
import com.biolog.biologserver.identification.domain.IdentificationProvider;
import com.biolog.biologserver.identification.domain.PlantOrgan;
import com.biolog.biologserver.identification.dto.IdentificationResponse;
import com.biolog.biologserver.identification.dto.PendingIdentification;
import com.biolog.biologserver.identification.service.IdentificationSaveTokenService;
import com.biolog.biologserver.observation.domain.Observation;
import com.biolog.biologserver.observation.domain.ObservationCandidate;
import com.biolog.biologserver.observation.domain.ObservationPhoto;
import com.biolog.biologserver.observation.dto.CreateObservationRequest;
import com.biolog.biologserver.observation.dto.ObservationAiIdentificationResponse;
import com.biolog.biologserver.observation.dto.ObservationCollectionEntryResponse;
import com.biolog.biologserver.observation.dto.ObservationCollectionPreview;
import com.biolog.biologserver.observation.dto.ObservationCollectionResponse;
import com.biolog.biologserver.observation.dto.ObservationCollectionSpeciesResponse;
import com.biolog.biologserver.observation.dto.ObservationDetailResponse;
import com.biolog.biologserver.observation.dto.ObservationMapResponse;
import com.biolog.biologserver.observation.dto.ObservationResponse;
import com.biolog.biologserver.observation.dto.RecentObservationsResponse;
import com.biolog.biologserver.observation.dto.UpdateObservationRequest;
import com.biolog.biologserver.observation.repository.ObservationCollectionEntryProjection;
import com.biolog.biologserver.observation.repository.ObservationCollectionObservationProjection;
import com.biolog.biologserver.observation.repository.ObservationCollectionTotalsProjection;
import com.biolog.biologserver.observation.repository.ObservationMapClusterProjection;
import com.biolog.biologserver.observation.repository.ObservationMapPointProjection;
import com.biolog.biologserver.observation.repository.ObservationRepository;
import com.biolog.biologserver.observation.repository.RecentObservationProjection;
import com.biolog.biologserver.storage.service.ObservationImageStorage;
import com.biolog.biologserver.storage.service.ProfilePhotoStorage;
import com.biolog.biologserver.user.domain.User;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ObservationServiceTests {
    private static final double SOUTH = 37.497;
    private static final double WEST = 126.997;
    private static final double NORTH = 37.503;
    private static final double EAST = 127.003;
    private static final ProfilePhotoStorage PROFILE_PHOTO_STORAGE =
            mock(ProfilePhotoStorage.class);

    @Test
    void returnsRecentPublicObservationsWithDisplayNameAndImageUrl() {
        ObservationRepository repository = mock(ObservationRepository.class);
        ObservationImageStorage imageStorage = mock(ObservationImageStorage.class);
        RecentObservationProjection projection = mock(RecentObservationProjection.class);
        UUID observationId = UUID.randomUUID();
        Instant capturedAt = Instant.parse("2026-09-10T01:00:00Z");
        when(projection.getObservationId()).thenReturn(observationId);
        when(projection.getKoreanName()).thenReturn("개나리");
        when(projection.getEnglishName()).thenReturn("Korean forsythia");
        when(projection.getScientificName()).thenReturn("Forsythia koreana");
        when(projection.getCapturedAt()).thenReturn(capturedAt);
        when(projection.getObserverId()).thenReturn(7);
        when(projection.getObserverNickname()).thenReturn("봄탐험가");
        when(projection.getPhotoKey()).thenReturn("recent/forsythia.jpg");
        when(repository.findRecentPublicObservations(PageRequest.of(0, 5)))
                .thenReturn(List.of(projection));
        when(imageStorage.createSavedImageReadUrl("recent/forsythia.jpg"))
                .thenReturn(URI.create("https://images.example/forsythia.jpg"));
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                imageStorage,
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        RecentObservationsResponse response = service.findRecent(5);

        assertEquals(1, response.observations().size());
        assertEquals(observationId, response.observations().getFirst().observationId());
        assertEquals("개나리", response.observations().getFirst().speciesName());
        assertEquals(capturedAt, response.observations().getFirst().capturedAt());
        assertEquals("봄탐험가", response.observations().getFirst().observerNickname());
        assertEquals(
                "https://images.example/forsythia.jpg",
                response.observations().getFirst().representativeImageUrl()
        );
        verify(repository).findRecentPublicObservations(PageRequest.of(0, 5));
    }

    @Test
    void rejectsInvalidRecentObservationLimit() {
        ObservationService service = new ObservationService(
                mock(ObservationRepository.class),
                mock(IdentificationSaveTokenService.class),
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ResponseStatusException tooSmall = assertThrows(
                ResponseStatusException.class,
                () -> service.findRecent(0)
        );
        ResponseStatusException tooLarge = assertThrows(
                ResponseStatusException.class,
                () -> service.findRecent(21)
        );

        assertEquals(HttpStatus.BAD_REQUEST, tooSmall.getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, tooLarge.getStatusCode());
    }

    @Test
    void preservesAiProviderModelVersionAndVisibilityWhenCreatingObservation() {
        PendingIdentification pending = new PendingIdentification(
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

        Observation observation = Observation.create(
                UUID.randomUUID(),
                mock(User.class),
                UUID.randomUUID().toString(),
                pending,
                0,
                List.of(),
                true
        );

        assertEquals(IdentificationProvider.PLANTNET, observation.getIdentificationProvider());
        assertEquals("2026-08-01", observation.getIdentificationModelVersion());
        assertFalse(observation.isUserSelectedLocation());
        assertTrue(observation.isInvisible());
        assertTrue(ObservationResponse.from(observation).isInvisible());
    }

    @Test
    void preservesUserSelectedLocationSourceWhenCreatingObservation() {
        PendingIdentification pending = new PendingIdentification(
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
                        List.of(),
                        0.91
                )),
                List.of(),
                37.5,
                127.0,
                0.0,
                1_000,
                1_000,
                true
        );

        Observation observation = Observation.create(
                UUID.randomUUID(),
                mock(User.class),
                UUID.randomUUID().toString(),
                pending,
                0,
                List.of(),
                false
        );

        assertTrue(observation.isUserSelectedLocation());
    }

    @Test
    void recognizesLegacyAlbumObservationFromLocationMetadata() {
        PendingIdentification pending = new PendingIdentification(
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
                        List.of(),
                        0.91
                )),
                List.of(),
                37.5,
                127.0,
                0.0,
                1_000,
                1_000,
                false
        );

        Observation observation = Observation.create(
                UUID.randomUUID(),
                mock(User.class),
                UUID.randomUUID().toString(),
                pending,
                0,
                List.of(),
                false
        );

        assertTrue(observation.isUserSelectedLocation());
    }

    @Test
    void updatesVisibilityForObservationOwner() {
        ObservationRepository repository = mock(ObservationRepository.class);
        Observation observation = mock(Observation.class);
        User owner = mock(User.class);
        UUID observationId = UUID.randomUUID();
        when(owner.getId()).thenReturn(7);
        when(observation.getUser()).thenReturn(owner);
        when(repository.findById(observationId)).thenReturn(Optional.of(observation));
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        service.update(owner, observationId, new UpdateObservationRequest(true));

        verify(observation).updateVisibility(true);
    }

    @Test
    void rejectsVisibilityUpdateFromAnotherUser() {
        ObservationRepository repository = mock(ObservationRepository.class);
        Observation observation = mock(Observation.class);
        User owner = mock(User.class);
        User viewer = mock(User.class);
        UUID observationId = UUID.randomUUID();
        when(owner.getId()).thenReturn(7);
        when(viewer.getId()).thenReturn(9);
        when(observation.getUser()).thenReturn(owner);
        when(repository.findById(observationId)).thenReturn(Optional.of(observation));
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.update(
                        viewer,
                        observationId,
                        new UpdateObservationRequest(true)
                )
        );

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        assertEquals("자신의 관찰 기록만 변경할 수 있습니다.", exception.getReason());
    }

    @Test
    void softDeletesOwnersObservationIdempotently() {
        PendingIdentification pending = new PendingIdentification(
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
        User owner = mock(User.class);
        when(owner.getId()).thenReturn(7);
        UUID observationId = UUID.randomUUID();
        Observation observation = Observation.create(
                observationId,
                owner,
                UUID.randomUUID().toString(),
                pending,
                0,
                List.of(),
                false
        );
        ObservationRepository repository = mock(ObservationRepository.class);
        when(repository.findById(observationId)).thenReturn(Optional.of(observation));
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        var deletion = mock(com.biolog.biologserver.contentdeletion.ContentDeletionService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "contentDeletionService", deletion);
        service.delete(owner, observationId);
        org.mockito.Mockito.verify(deletion).deleteObservation(observationId, owner.getId());
        org.junit.jupiter.api.Assertions.assertNull(observation.getDeletedAt());
    }

    @Test
    void rejectsDeletingAnotherUsersObservation() {
        ObservationRepository repository = mock(ObservationRepository.class);
        Observation observation = mock(Observation.class);
        User owner = mock(User.class);
        User viewer = mock(User.class);
        UUID observationId = UUID.randomUUID();
        when(owner.getId()).thenReturn(7);
        when(viewer.getId()).thenReturn(9);
        when(observation.getUser()).thenReturn(owner);
        when(repository.findById(observationId)).thenReturn(Optional.of(observation));
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.delete(viewer, observationId)
        );

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
    }

    @Test
    void returnsNotFoundWhenDeletingMissingObservation() {
        ObservationRepository repository = mock(ObservationRepository.class);
        User owner = mock(User.class);
        UUID observationId = UUID.randomUUID();
        when(repository.findById(observationId)).thenReturn(Optional.empty());
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.delete(owner, observationId)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        assertEquals("관찰 기록을 찾을 수 없습니다.", exception.getReason());
    }

    @Test
    void rejectsUpdatesToDeletedObservation() {
        ObservationRepository repository = mock(ObservationRepository.class);
        Observation observation = mock(Observation.class);
        User owner = mock(User.class);
        UUID observationId = UUID.randomUUID();
        when(owner.getId()).thenReturn(7);
        when(observation.getUser()).thenReturn(owner);
        when(observation.isDeleted()).thenReturn(true);
        when(repository.findById(observationId)).thenReturn(Optional.of(observation));
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.update(owner, observationId, new UpdateObservationRequest(true))
        );

        assertEquals(HttpStatus.GONE, exception.getStatusCode());
        assertEquals("삭제된 관찰내역입니다.", exception.getReason());
    }

    @Test
    void returnsAllMapPointsWithoutLoadingObservationImages() {
        ObservationRepository repository = mock(ObservationRepository.class);
        IdentificationSaveTokenService tokenService = mock(IdentificationSaveTokenService.class);
        ObservationImageStorage imageStorage = mock(ObservationImageStorage.class);
        TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
        User user = mock(User.class);
        UUID mineId = UUID.randomUUID();
        UUID otherId = UUID.randomUUID();
        Instant capturedAt = Instant.parse("2026-08-17T01:00:00Z");
        when(user.getId()).thenReturn(7);
        when(repository.findMapPoints(7, SOUTH, WEST, NORTH, EAST, "%민들레%"))
                .thenReturn(List.of(
                        new ObservationMapPointProjection(
                                mineId, "민들레", "Common dandelion",
                                "Taraxacum officinale",
                                37.5, 127.0, false, capturedAt, 7
                        ),
                        new ObservationMapPointProjection(
                                otherId, "제비꽃", "Manchurian violet",
                                "Viola mandshurica",
                                37.501, 127.001, true, capturedAt, 9
                        )
                ));
        ObservationService service = new ObservationService(
                repository,
                tokenService,
                imageStorage,
                PROFILE_PHOTO_STORAGE,
                transactionTemplate,
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ObservationMapResponse response = service.findForMap(
                user.getId(), SOUTH, WEST, NORTH, EAST, 19, "observations", " 민들레 "
        );

        assertEquals(2, response.markers().size());
        assertEquals(mineId, response.markers().getFirst().observationId());
        assertTrue(response.markers().getFirst().isMine());
        assertFalse(response.markers().get(1).isMine());
        assertFalse(response.markers().getFirst().isUserSelectedLocation());
        assertTrue(response.markers().get(1).isUserSelectedLocation());
        assertNull(response.markers().getFirst().count());
        verifyNoInteractions(imageStorage);
    }

    @Test
    void buildsCollectionTotalsAndRepresentativeImageUrls() {
        ObservationRepository repository = mock(ObservationRepository.class);
        ObservationImageStorage imageStorage = mock(ObservationImageStorage.class);
        ObservationCollectionEntryProjection dandelion = mock(
                ObservationCollectionEntryProjection.class
        );
        ObservationCollectionEntryProjection violet = mock(
                ObservationCollectionEntryProjection.class
        );
        ObservationCollectionTotalsProjection totals = mock(
                ObservationCollectionTotalsProjection.class
        );
        Instant firstObservedAt = Instant.parse("2026-08-01T01:00:00Z");
        Instant lastObservedAt = Instant.parse("2026-08-20T01:00:00Z");
        when(dandelion.getSpeciesName()).thenReturn("민들레");
        when(dandelion.getScientificName()).thenReturn("Taraxacum officinale");
        when(dandelion.getObservationCount()).thenReturn(3L);
        when(dandelion.getInvisibleObservationCount()).thenReturn(2L);
        when(dandelion.getFirstObservedAt()).thenReturn(firstObservedAt);
        when(dandelion.getLastObservedAt()).thenReturn(lastObservedAt);
        when(dandelion.getRepresentativePhotoKey())
                .thenReturn("development/observations/dandelion.jpg");
        when(violet.getSpeciesName()).thenReturn("제비꽃");
        when(violet.getScientificName()).thenReturn("Viola mandshurica");
        when(violet.getObservationCount()).thenReturn(1L);
        when(violet.getFirstObservedAt()).thenReturn(
                lastObservedAt.atOffset(ZoneOffset.UTC)
        );
        when(violet.getLastObservedAt()).thenReturn(
                lastObservedAt.atOffset(ZoneOffset.UTC)
        );
        when(violet.getRepresentativePhotoKey()).thenReturn(null);
        when(totals.getSpeciesCount()).thenReturn(2L);
        when(totals.getObservationCount()).thenReturn(4L);
        when(repository.findCollectionTotals(7, 7)).thenReturn(totals);
        when(repository.findCollectionEntries(
                7, 7, false, null, null, PageRequest.of(0, 21)
        ))
                .thenReturn(List.of(dandelion, violet));
        when(imageStorage.createSavedImageReadUrl("development/observations/dandelion.jpg"))
                .thenReturn(URI.create("https://bucket.test/dandelion.jpg?signature=test"));
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                imageStorage,
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ObservationCollectionResponse response = service.findCollection(7, 7, null);

        assertEquals(2, response.speciesCount());
        assertEquals(4L, response.observationCount());
        assertEquals(2L, response.entries().getFirst().invisibleObservationCount());
        assertEquals("민들레", response.entries().getFirst().speciesName());
        assertEquals(
                "https://bucket.test/dandelion.jpg?signature=test",
                response.entries().getFirst().representativeImageUrl()
        );
        assertNull(response.entries().get(1).representativeImageUrl());
        assertEquals(lastObservedAt, response.entries().get(1).firstObservedAt());
        assertEquals(lastObservedAt, response.entries().get(1).lastObservedAt());
        assertNull(response.nextCursor());
        verify(repository).findCollectionEntries(
                7, 7, false, null, null, PageRequest.of(0, 21)
        );
        verify(imageStorage).createSavedImageReadUrl("development/observations/dandelion.jpg");
    }

    @Test
    void pagesCollectionEntriesWithOpaqueCursorAndFullTotals() {
        ObservationRepository repository = mock(ObservationRepository.class);
        ObservationCollectionTotalsProjection totals = mock(
                ObservationCollectionTotalsProjection.class
        );
        Instant latestObservedAt = Instant.parse("2026-08-20T01:00:00Z");
        List<ObservationCollectionEntryProjection> queried = new ArrayList<>();
        for (int index = 0; index < 21; index++) {
            ObservationCollectionEntryProjection entry = mock(
                    ObservationCollectionEntryProjection.class
            );
            Instant observedAt = latestObservedAt.minusSeconds(index);
            String scientificName = "Species " + index;
            when(entry.getSpeciesName()).thenReturn(scientificName);
            when(entry.getScientificName()).thenReturn(scientificName);
            when(entry.getObservationCount()).thenReturn(1L);
            when(entry.getFirstObservedAt()).thenReturn(observedAt);
            when(entry.getLastObservedAt()).thenReturn(observedAt);
            queried.add(entry);
        }
        when(totals.getSpeciesCount()).thenReturn(21L);
        when(totals.getObservationCount()).thenReturn(21L);
        when(repository.findCollectionTotals(7, 7)).thenReturn(totals);
        when(repository.findCollectionEntries(
                7, 7, false, null, null, PageRequest.of(0, 21)
        ))
                .thenReturn(queried);
        when(repository.findCollectionEntries(
                7,
                7,
                true,
                latestObservedAt.minusSeconds(19),
                "Species 19",
                PageRequest.of(0, 21)
        )).thenReturn(List.of(queried.getLast()));
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ObservationCollectionResponse firstPage = service.findCollection(7, 7, null);
        ObservationCollectionResponse secondPage = service.findCollection(
                7,
                7,
                firstPage.nextCursor()
        );

        assertEquals(21, firstPage.speciesCount());
        assertEquals(21L, firstPage.observationCount());
        assertEquals(20, firstPage.entries().size());
        assertNotNull(firstPage.nextCursor());
        assertEquals(List.of("Species 20"), secondPage.entries().stream()
                .map(ObservationCollectionEntryResponse::scientificName)
                .toList());
        assertNull(secondPage.nextCursor());
        verify(repository).findCollectionEntries(
                7,
                7,
                true,
                latestObservedAt.minusSeconds(19),
                "Species 19",
                PageRequest.of(0, 21)
        );
    }

    @Test
    void rejectsInvalidCollectionEntriesCursorBeforeQueryingRepository() {
        ObservationRepository repository = mock(ObservationRepository.class);
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.findCollection(7, 7, "not-a-valid-cursor")
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertEquals("유효한 도감 페이지 커서가 필요합니다.", exception.getReason());
        verifyNoInteractions(repository);
    }

    @Test
    void buildsCollectionPreviewFromTotalsAndLatestThreeSpecies() {
        ObservationRepository repository = mock(ObservationRepository.class);
        ObservationImageStorage imageStorage = mock(ObservationImageStorage.class);
        ObservationCollectionTotalsProjection totals = mock(
                ObservationCollectionTotalsProjection.class
        );
        ObservationCollectionEntryProjection entry = mock(
                ObservationCollectionEntryProjection.class
        );
        when(totals.getSpeciesCount()).thenReturn(8L);
        when(totals.getObservationCount()).thenReturn(14L);
        when(totals.getInvisibleObservationCount()).thenReturn(2L);
        when(repository.findCollectionTotals(7, 7)).thenReturn(totals);
        when(repository.findCollectionEntries(
                7, 7, false, null, null, PageRequest.of(0, 3)
        ))
                .thenReturn(List.of(entry));
        when(entry.getSpeciesName()).thenReturn("민들레");
        when(entry.getScientificName()).thenReturn("Taraxacum officinale");
        when(entry.getFirstObservedAt()).thenReturn(Instant.parse("2026-08-01T01:00:00Z"));
        when(entry.getLastObservedAt()).thenReturn(Instant.parse("2026-08-20T01:00:00Z"));
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                imageStorage,
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ObservationCollectionPreview response = service.findCollectionPreview(7, 7);

        assertEquals(8, response.speciesCount());
        assertEquals(14L, response.observationCount());
        assertEquals(2L, response.invisibleObservationCount());
        assertEquals(1, response.entries().size());
        assertEquals("민들레", response.entries().getFirst().speciesName());
        verify(repository).findCollectionEntries(
                7, 7, false, null, null, PageRequest.of(0, 3)
        );
    }

    @Test
    void pagesCollectionSpeciesWithOpaqueCursorAndMixedDatabaseTimeTypes() {
        ObservationRepository repository = mock(ObservationRepository.class);
        ObservationImageStorage imageStorage = mock(ObservationImageStorage.class);
        ObservationCollectionEntryProjection summary = mock(
                ObservationCollectionEntryProjection.class
        );
        Instant firstObservedAt = Instant.parse("2026-08-01T01:00:00Z");
        Instant latestObservedAt = Instant.parse("2026-08-21T01:00:00Z");
        when(summary.getSpeciesName()).thenReturn("민들레");
        when(summary.getScientificName()).thenReturn("Taraxacum officinale");
        when(summary.getObservationCount()).thenReturn(21L);
        when(summary.getFirstObservedAt()).thenReturn(
                firstObservedAt.atOffset(ZoneOffset.UTC)
        );
        when(summary.getLastObservedAt()).thenReturn(latestObservedAt);
        when(summary.getRepresentativePhotoKey())
                .thenReturn("development/observations/latest.jpg");
        when(repository.findCollectionSpeciesEntry(7, 7, "Taraxacum officinale"))
                .thenReturn(Optional.of(summary));
        when(imageStorage.createSavedImageReadUrl("development/observations/latest.jpg"))
                .thenReturn(URI.create("https://bucket.test/latest.jpg?signature=test"));

        List<ObservationCollectionObservationProjection> queried = new ArrayList<>();
        for (int index = 0; index < 21; index++) {
            UUID observationId = UUID.fromString(
                    "00000000-0000-0000-0000-%012d".formatted(100 - index)
            );
            Instant capturedAt = latestObservedAt.minusSeconds(index);
            queried.add(collectionObservation(
                    observationId,
                    index % 2 == 0
                            ? capturedAt
                            : capturedAt.atOffset(ZoneOffset.UTC),
                    index == 0 ? "development/observations/latest.jpg" : null,
                    index == 0
            ));
        }
        when(repository.findCollectionSpeciesObservations(
                7,
                7,
                "Taraxacum officinale",
                false,
                null,
                null,
                21
        )).thenReturn(queried);
        ObservationCollectionObservationProjection nextPageObservation = collectionObservation(
                UUID.fromString("00000000-0000-0000-0000-000000000080"),
                latestObservedAt.minusSeconds(20),
                null,
                false
        );
        Instant pageCursorTime = latestObservedAt.minusSeconds(19);
        UUID pageCursorId = assertInstanceOf(UUID.class, queried.get(19).getObservationId());
        when(repository.findCollectionSpeciesObservations(
                7,
                7,
                "Taraxacum officinale",
                true,
                pageCursorTime,
                pageCursorId.toString(),
                21
        )).thenReturn(List.of(nextPageObservation));
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                imageStorage,
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ObservationCollectionSpeciesResponse firstPage = service.findCollectionSpecies(
                7,
                7,
                " Taraxacum officinale ",
                null
        );
        ObservationCollectionSpeciesResponse secondPage = service.findCollectionSpecies(
                7,
                7,
                "Taraxacum officinale",
                firstPage.nextCursor()
        );

        assertEquals(20, firstPage.observations().size());
        assertTrue(firstPage.nextCursor() != null && !firstPage.nextCursor().isBlank());
        assertEquals(latestObservedAt, firstPage.observations().getFirst().capturedAt());
        assertTrue(firstPage.observations().getFirst().isInvisible());
        assertEquals(
                "https://bucket.test/latest.jpg?signature=test",
                firstPage.representativeImageUrl()
        );
        assertEquals(1, secondPage.observations().size());
        assertEquals(latestObservedAt.minusSeconds(20), secondPage.observations().getFirst().capturedAt());
        assertNull(secondPage.nextCursor());
        verify(repository).findCollectionSpeciesObservations(
                7,
                7,
                "Taraxacum officinale",
                true,
                pageCursorTime,
                pageCursorId.toString(),
                21
        );
    }

    @Test
    void rejectsInvalidCollectionSpeciesCursorBeforeQueryingRepository() {
        ObservationRepository repository = mock(ObservationRepository.class);
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.findCollectionSpecies(
                        7,
                        7,
                        "Taraxacum officinale",
                        "not-a-valid-cursor"
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertEquals("유효한 도감 페이지 커서가 필요합니다.", exception.getReason());
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsCollectionSpeciesCursorContainingInvalidTimestamp() {
        ObservationRepository repository = mock(ObservationRepository.class);
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );
        String cursor = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(("not-an-instant\n" + UUID.randomUUID())
                        .getBytes(StandardCharsets.UTF_8));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.findCollectionSpecies(
                        7,
                        7,
                        "Taraxacum officinale",
                        cursor
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertEquals("유효한 도감 페이지 커서가 필요합니다.", exception.getReason());
        verifyNoInteractions(repository);
    }

    @Test
    void returnsNotFoundForSpeciesOutsideUsersCollection() {
        ObservationRepository repository = mock(ObservationRepository.class);
        when(repository.findCollectionSpeciesEntry(7, 7, "Taraxacum officinale"))
                .thenReturn(Optional.empty());
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.findCollectionSpecies(
                        7,
                        7,
                        "Taraxacum officinale",
                        null
                )
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        assertEquals("도감에서 식물 종을 찾을 수 없습니다.", exception.getReason());
    }

    @Test
    void usesClustersThroughZoomEighteenAndPreservesLargeCounts() {
        ObservationRepository repository = mock(ObservationRepository.class);
        IdentificationSaveTokenService tokenService = mock(IdentificationSaveTokenService.class);
        ObservationImageStorage imageStorage = mock(ObservationImageStorage.class);
        TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
        User user = mock(User.class);
        ObservationMapClusterProjection count999 = clusterProjection(999L, 37.5, 127.0);
        ObservationMapClusterProjection count1000 = clusterProjection(1_000L, 37.6, 127.1);
        when(user.getId()).thenReturn(7);
        when(repository.findMapClusters(
                7, SOUTH, WEST, NORTH, EAST, 67_108_864.0, 64.0, null
        )).thenReturn(List.of(count999, count1000));
        ObservationService service = new ObservationService(
                repository,
                tokenService,
                imageStorage,
                PROFILE_PHOTO_STORAGE,
                transactionTemplate,
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ObservationMapResponse response = service.findForMap(
                user.getId(), SOUTH, WEST, NORTH, EAST, 18, "clusters", null
        );

        assertEquals(999L, response.markers().getFirst().count());
        assertEquals(1_000L, response.markers().get(1).count());
        assertEquals("cluster", response.markers().getFirst().type());
        verifyNoInteractions(imageStorage);
    }

    @Test
    void rejectsModeThatDoesNotMatchZoomBoundary() {
        ObservationService service = new ObservationService(
                mock(ObservationRepository.class),
                mock(IdentificationSaveTokenService.class),
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );
        User user = mock(User.class);

        ResponseStatusException clusterAboveZoomEighteen = assertThrows(
                ResponseStatusException.class,
                () -> service.findForMap(
                        user.getId(), SOUTH, WEST, NORTH, EAST, 18.1, "clusters", null
                )
        );
        ResponseStatusException pointsAtZoomEighteen = assertThrows(
                ResponseStatusException.class,
                () -> service.findForMap(
                        user.getId(), SOUTH, WEST, NORTH, EAST, 18, "observations", null
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST, clusterAboveZoomEighteen.getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, pointsAtZoomEighteen.getStatusCode());
    }

    @Test
    void returnsOrderedPhotosWithOrgansAndKeepsRepresentativeImageUrl() {
        ObservationRepository repository = mock(ObservationRepository.class);
        IdentificationSaveTokenService tokenService = mock(IdentificationSaveTokenService.class);
        ObservationImageStorage imageStorage = mock(ObservationImageStorage.class);
        TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
        User currentUser = mock(User.class);
        User observer = mock(User.class);
        Observation observation = mock(Observation.class);
        ObservationPhoto flowerPhoto = mock(ObservationPhoto.class);
        ObservationPhoto leafPhoto = mock(ObservationPhoto.class);
        ObservationCandidate topCandidate = mock(ObservationCandidate.class);
        ObservationCandidate selectedCandidate = mock(ObservationCandidate.class);
        UUID observationId = UUID.randomUUID();
        Instant capturedAt = Instant.parse("2026-08-17T01:00:00Z");
        when(currentUser.getId()).thenReturn(7);
        when(observer.getId()).thenReturn(9);
        when(observer.getNickname()).thenReturn("풀친구");
        when(observer.getPublicNickname()).thenReturn("풀친구");
        when(observer.getProfilePhotoPath()).thenReturn(
                "development/profile_photos/9/profile.jpg"
        );
        when(observer.getPublicProfilePhotoPath()).thenReturn(
                "development/profile_photos/9/profile.jpg"
        );
        when(observation.getId()).thenReturn(observationId);
        when(observation.getUser()).thenReturn(observer);
        when(observation.getSelectedKoreanName()).thenReturn("민들레");
        when(observation.getSelectedScientificNameWithoutAuthor()).thenReturn("Taraxacum officinale");
        when(observation.getLatitude()).thenReturn(37.5);
        when(observation.getLongitude()).thenReturn(127.0);
        when(observation.getCapturedAt()).thenReturn(capturedAt);
        when(observation.getIdentificationProvider()).thenReturn(IdentificationProvider.PLANTNET);
        when(observation.getIdentificationModelVersion()).thenReturn("2026-08-01");
        when(observation.getSelectedCandidateIndex()).thenReturn(1);
        when(observation.getPhotos()).thenReturn(List.of(flowerPhoto, leafPhoto));
        when(flowerPhoto.getImageIndex()).thenReturn(0);
        when(flowerPhoto.getS3ObjectKey()).thenReturn("development/observations/9/flower.jpg");
        when(flowerPhoto.getOrgan()).thenReturn(PlantOrgan.FLOWER);
        when(leafPhoto.getImageIndex()).thenReturn(1);
        when(leafPhoto.getS3ObjectKey()).thenReturn("development/observations/9/leaf.jpg");
        when(leafPhoto.getOrgan()).thenReturn(PlantOrgan.LEAF);
        when(repository.findDetailById(observationId)).thenReturn(Optional.of(observation));
        when(topCandidate.getCandidateIndex()).thenReturn(0);
        when(topCandidate.getScientificNameWithoutAuthor()).thenReturn("Taraxacum officinale");
        when(topCandidate.getKoreanName()).thenReturn("민들레");
        when(topCandidate.getScore()).thenReturn(0.91);
        when(selectedCandidate.getCandidateIndex()).thenReturn(1);
        when(selectedCandidate.getScientificNameWithoutAuthor()).thenReturn("Taraxacum coreanum");
        when(selectedCandidate.getKoreanName()).thenReturn(null);
        when(selectedCandidate.getScore()).thenReturn(0.37);
        when(repository.findCandidatesByObservationIdOrderByCandidateIndex(observationId))
                .thenReturn(List.of(topCandidate, selectedCandidate));
        when(imageStorage.createSavedImageReadUrl("development/observations/9/flower.jpg"))
                .thenReturn(URI.create("https://bucket.test/flower.jpg?signature=test"));
        when(imageStorage.createSavedImageReadUrl("development/observations/9/leaf.jpg"))
                .thenReturn(URI.create("https://bucket.test/leaf.jpg?signature=test"));
        when(PROFILE_PHOTO_STORAGE.createThumbnailReadUrl(
                "development/profile_photos/9/profile.jpg"
        )).thenReturn(URI.create("https://bucket.test/profile_photos/9/thumbnail.jpg"));
        ObservationService service = new ObservationService(
                repository,
                tokenService,
                imageStorage,
                PROFILE_PHOTO_STORAGE,
                transactionTemplate,
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ObservationDetailResponse response = service.findDetail(currentUser.getId(), observationId);

        assertEquals(9, response.observerId());
        assertEquals("풀친구", response.observerNickname());
        assertEquals(
                "https://bucket.test/profile_photos/9/thumbnail.jpg",
                response.observerThumbnailUrl()
        );
        assertEquals("https://bucket.test/flower.jpg?signature=test", response.imageUrl());
        assertEquals(2, response.photos().size());
        assertEquals(0, response.photos().getFirst().imageIndex());
        assertEquals(PlantOrgan.FLOWER, response.photos().getFirst().organ());
        assertEquals(1, response.photos().get(1).imageIndex());
        assertEquals(PlantOrgan.LEAF, response.photos().get(1).organ());
        assertFalse(response.isMine());
        assertEquals("plantnet", response.aiIdentification().provider());
        assertEquals("2026-08-01", response.aiIdentification().modelVersion());
        assertEquals(1, response.aiIdentification().selectedCandidateIndex());
        assertEquals("민들레", response.aiIdentification().candidates().getFirst().speciesName());
        assertEquals(
                "Taraxacum coreanum",
                response.aiIdentification().candidates().get(1).speciesName()
        );
        assertEquals(0.37, response.aiIdentification().candidates().get(1).confidence());
        verify(imageStorage).createSavedImageReadUrl("development/observations/9/flower.jpg");
        verify(imageStorage).createSavedImageReadUrl("development/observations/9/leaf.jpg");
    }

    @Test
    void returnsEmptyPhotoDetailsWhenObservationHasNoPhotos() {
        ObservationRepository repository = mock(ObservationRepository.class);
        ObservationImageStorage imageStorage = mock(ObservationImageStorage.class);
        Observation observation = mock(Observation.class);
        User observer = mock(User.class);
        UUID observationId = UUID.randomUUID();
        when(observer.getId()).thenReturn(9);
        when(observer.getNickname()).thenReturn("풀친구");
        when(observation.getId()).thenReturn(observationId);
        when(observation.getUser()).thenReturn(observer);
        when(observation.getSelectedKoreanName()).thenReturn("민들레");
        when(observation.getSelectedScientificNameWithoutAuthor())
                .thenReturn("Taraxacum officinale");
        when(observation.getCapturedAt()).thenReturn(Instant.parse("2026-08-17T01:00:00Z"));
        when(observation.getPhotos()).thenReturn(List.of());
        when(repository.findDetailById(observationId)).thenReturn(Optional.of(observation));
        when(repository.findCandidatesByObservationIdOrderByCandidateIndex(observationId))
                .thenReturn(List.of());
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                imageStorage,
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ObservationDetailResponse response = service.findDetail(null, observationId);

        assertNull(response.imageUrl());
        assertTrue(response.photos().isEmpty());
        assertNull(response.aiIdentification());
        verifyNoInteractions(imageStorage);
    }

    @Test
    void rejectsInvisibleObservationDetailForGuest() {
        ObservationRepository repository = mock(ObservationRepository.class);
        ObservationImageStorage imageStorage = mock(ObservationImageStorage.class);
        Observation observation = mock(Observation.class);
        User owner = mock(User.class);
        UUID observationId = UUID.randomUUID();
        when(owner.getId()).thenReturn(7);
        when(observation.getUser()).thenReturn(owner);
        when(observation.isInvisible()).thenReturn(true);
        when(repository.findDetailById(observationId)).thenReturn(Optional.of(observation));
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                imageStorage,
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.findDetail(null, observationId)
        );

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        assertEquals("비공개 전환된 관찰내역입니다.", exception.getReason());
        verifyNoInteractions(imageStorage);
    }

    @Test
    void deletedObservationDetailTakesPriorityOverInvisibleStatus() {
        ObservationRepository repository = mock(ObservationRepository.class);
        Observation observation = mock(Observation.class);
        User owner = mock(User.class);
        UUID observationId = UUID.randomUUID();
        when(owner.getId()).thenReturn(7);
        when(observation.getUser()).thenReturn(owner);
        when(observation.isDeleted()).thenReturn(true);
        when(observation.isInvisible()).thenReturn(true);
        when(repository.findDetailById(observationId)).thenReturn(Optional.of(observation));
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.findDetail(null, observationId)
        );

        assertEquals(HttpStatus.GONE, exception.getStatusCode());
        assertEquals("삭제된 관찰내역입니다.", exception.getReason());
    }

    @Test
    void returnsInvisibleObservationDetailForOwner() {
        ObservationRepository repository = mock(ObservationRepository.class);
        Observation observation = mock(Observation.class);
        User owner = mock(User.class);
        UUID observationId = UUID.randomUUID();
        when(owner.getId()).thenReturn(7);
        when(owner.getNickname()).thenReturn("관찰자");
        when(observation.getId()).thenReturn(observationId);
        when(observation.getUser()).thenReturn(owner);
        when(observation.isInvisible()).thenReturn(true);
        when(observation.isUserSelectedLocation()).thenReturn(true);
        when(observation.getSelectedScientificNameWithoutAuthor())
                .thenReturn("Taraxacum officinale");
        when(observation.getCapturedAt()).thenReturn(Instant.parse("2026-08-17T01:00:00Z"));
        when(observation.getPhotos()).thenReturn(List.of());
        when(repository.findDetailById(observationId)).thenReturn(Optional.of(observation));
        when(repository.findCandidatesByObservationIdOrderByCandidateIndex(observationId))
                .thenReturn(List.of());
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ObservationDetailResponse response = service.findDetail(7, observationId);

        assertTrue(response.isMine());
        assertTrue(response.isInvisible());
        assertTrue(response.isUserSelectedLocation());
    }

    @Test
    void returnsStoredIdentificationProviderAndEnglishName() {
        ObservationRepository repository = mock(ObservationRepository.class);
        Observation observation = mock(Observation.class);
        ObservationCandidate candidate = mock(ObservationCandidate.class);
        User observer = mock(User.class);
        UUID observationId = UUID.randomUUID();
        when(observer.getId()).thenReturn(9);
        when(observer.getNickname()).thenReturn("풀친구");
        when(observation.getId()).thenReturn(observationId);
        when(observation.getUser()).thenReturn(observer);
        when(observation.getSelectedScientificNameWithoutAuthor())
                .thenReturn("Taraxacum officinale");
        when(observation.getSelectedEnglishName()).thenReturn("Common dandelion");
        when(observation.getIdentificationProvider()).thenReturn(IdentificationProvider.PLANTNET);
        when(observation.getIdentificationModelVersion()).thenReturn("2026-08-01");
        when(observation.getCapturedAt()).thenReturn(Instant.parse("2026-08-17T01:00:00Z"));
        when(observation.getPhotos()).thenReturn(List.of());
        when(candidate.getScientificNameWithoutAuthor()).thenReturn("Taraxacum officinale");
        when(candidate.getEnglishName()).thenReturn("Common dandelion");
        when(candidate.getScore()).thenReturn(0.91);
        when(repository.findDetailById(observationId)).thenReturn(Optional.of(observation));
        when(repository.findCandidatesByObservationIdOrderByCandidateIndex(observationId))
                .thenReturn(List.of(candidate));
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ObservationDetailResponse detail = service.findDetail(null, observationId);
        ObservationAiIdentificationResponse response = detail.aiIdentification();

        assertEquals("plantnet", response.provider());
        assertEquals("2026-08-01", response.modelVersion());
        assertEquals("Common dandelion", response.candidates().getFirst().speciesName());
        assertEquals("Common dandelion", detail.speciesName());
    }

    @Test
    void returnsGuestMapPointsWithoutMarkingThemAsMine() {
        ObservationRepository repository = mock(ObservationRepository.class);
        Instant capturedAt = Instant.parse("2026-08-17T01:00:00Z");
        UUID observationId = UUID.randomUUID();
        when(repository.findMapPoints(null, SOUTH, WEST, NORTH, EAST, null))
                .thenReturn(List.of(new ObservationMapPointProjection(
                        observationId,
                        "민들레",
                        "Common dandelion",
                        "Taraxacum officinale",
                        37.5,
                        127.0,
                        false,
                        capturedAt,
                        7
                )));
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ObservationMapResponse response = service.findForMap(
                null, SOUTH, WEST, NORTH, EAST, 19, "observations", null
        );

        assertEquals(1, response.markers().size());
        assertFalse(response.markers().getFirst().isMine());
    }

    @Test
    void rejectsMapBoundsWiderThanFourThousandNinetySixWorldPixels() {
        ObservationService service = new ObservationService(
                mock(ObservationRepository.class),
                mock(IdentificationSaveTokenService.class),
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.findForMap(
                        null, 37.49, 126.99, 37.51, 127.01, 19, "observations", null
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertEquals(
                "현재 확대 수준에 비해 조회 범위가 너무 넓습니다. 지도를 확대해 주세요.",
                exception.getReason()
        );
    }

    @Test
    void escapesLikeWildcardsInMapSearch() {
        ObservationRepository repository = mock(ObservationRepository.class);
        when(repository.findMapPoints(null, SOUTH, WEST, NORTH, EAST, "%100!%!!초!_%"))
                .thenReturn(List.of());
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        service.findForMap(
                null, SOUTH, WEST, NORTH, EAST, 19, "observations", " 100%!초_ "
        );

        verify(repository).findMapPoints(null, SOUTH, WEST, NORTH, EAST, "%100!%!!초!_%");
    }

    @Test
    void allowsMapSearchAtFiftyCharacters() {
        ObservationRepository repository = mock(ObservationRepository.class);
        String query = "가".repeat(50);
        when(repository.findMapPoints(null, SOUTH, WEST, NORTH, EAST, "%" + query + "%"))
                .thenReturn(List.of());
        ObservationService service = new ObservationService(
                repository,
                mock(IdentificationSaveTokenService.class),
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        service.findForMap(
                null, SOUTH, WEST, NORTH, EAST, 19, "observations", query
        );

        verify(repository).findMapPoints(null, SOUTH, WEST, NORTH, EAST, "%" + query + "%");
    }

    @Test
    void rejectsMapSearchLongerThanFiftyCharacters() {
        ObservationService service = new ObservationService(
                mock(ObservationRepository.class),
                mock(IdentificationSaveTokenService.class),
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.findForMap(
                        null,
                        SOUTH,
                        WEST,
                        NORTH,
                        EAST,
                        19,
                        "observations",
                        "가".repeat(51)
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertEquals("검색어는 50자 이하로 입력해 주세요.", exception.getReason());
    }

    @Test
    void rejectsIdempotencyKeyThatDoesNotMatchIdentification() {
        ObservationRepository repository = mock(ObservationRepository.class);
        IdentificationSaveTokenService tokenService = mock(IdentificationSaveTokenService.class);
        ObservationImageStorage imageStorage = mock(ObservationImageStorage.class);
        TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
        User user = mock(User.class);
        UUID identificationId = UUID.randomUUID();
        String differentIdempotencyKey = UUID.randomUUID().toString();
        PendingIdentification pending = new PendingIdentification(
                identificationId,
                7,
                List.of(),
                List.of(),
                37.0,
                127.0,
                10.0,
                1_000,
                1_000
        );
        when(user.getId()).thenReturn(7);
        when(repository.findByUserIdAndIdempotencyKey(7, differentIdempotencyKey))
                .thenReturn(Optional.empty());
        when(tokenService.verify("save-token", 7)).thenReturn(pending);
        ObservationService service = new ObservationService(
                repository,
                tokenService,
                imageStorage,
                PROFILE_PHOTO_STORAGE,
                transactionTemplate,
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.save(
                        user,
                        differentIdempotencyKey,
                        new CreateObservationRequest("save-token", 0)
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertEquals("Idempotency-Key가 동정 결과와 일치하지 않습니다.", exception.getReason());
        verifyNoInteractions(imageStorage, transactionTemplate);
    }

    @Test
    void rejectsAlbumObservationWithoutCustomLocation() {
        ObservationRepository repository = mock(ObservationRepository.class);
        IdentificationSaveTokenService tokenService = mock(IdentificationSaveTokenService.class);
        ObservationImageStorage imageStorage = mock(ObservationImageStorage.class);
        TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
        User user = mock(User.class);
        UUID identificationId = UUID.randomUUID();
        PendingIdentification pending = new PendingIdentification(
                identificationId,
                7,
                null,
                null,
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
                0.0,
                0.0,
                0.0,
                1_000,
                1_000,
                true
        );
        when(user.getId()).thenReturn(7);
        when(repository.findByUserIdAndIdempotencyKey(7, identificationId.toString()))
                .thenReturn(Optional.empty());
        when(tokenService.verify("save-token", 7)).thenReturn(pending);
        ObservationService service = new ObservationService(
                repository,
                tokenService,
                imageStorage,
                PROFILE_PHOTO_STORAGE,
                transactionTemplate,
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.save(
                        user,
                        identificationId.toString(),
                        new CreateObservationRequest("save-token", 0)
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertEquals("앨범 관찰의 위치를 선택해 주세요.", exception.getReason());
        verifyNoInteractions(imageStorage, transactionTemplate);
    }

    @Test
    void rejectsCreationRetryForDeletedObservation() {
        ObservationRepository repository = mock(ObservationRepository.class);
        IdentificationSaveTokenService tokenService = mock(IdentificationSaveTokenService.class);
        User user = mock(User.class);
        Observation deleted = mock(Observation.class);
        String idempotencyKey = UUID.randomUUID().toString();
        when(user.getId()).thenReturn(7);
        when(deleted.isDeleted()).thenReturn(true);
        when(repository.findByUserIdAndIdempotencyKey(7, idempotencyKey))
                .thenReturn(Optional.of(deleted));
        ObservationService service = new ObservationService(
                repository,
                tokenService,
                mock(ObservationImageStorage.class),
                PROFILE_PHOTO_STORAGE,
                mock(TransactionTemplate.class),
                mock(ChallengeService.class),
                mock(PublicCatalogService.class)
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.save(
                        user,
                        idempotencyKey,
                        new CreateObservationRequest("save-token", 0)
                )
        );

        assertEquals(HttpStatus.GONE, exception.getStatusCode());
        assertEquals("삭제된 관찰내역입니다.", exception.getReason());
        verifyNoInteractions(tokenService);
    }

    @Test
    void idempotentReplayReturnsNoNewChallengeUnlocks() {
        ObservationRepository repository = mock(ObservationRepository.class);
        IdentificationSaveTokenService tokenService = mock(IdentificationSaveTokenService.class);
        ObservationImageStorage imageStorage = mock(ObservationImageStorage.class);
        TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
        ChallengeService challenges = mock(ChallengeService.class);
        User user = mock(User.class);
        Observation existing = mock(Observation.class);
        UUID observationId = UUID.randomUUID();
        String idempotencyKey = "idempotency-key-1";
        when(user.getId()).thenReturn(7);
        when(existing.getId()).thenReturn(observationId);
        when(existing.getCreatedAt()).thenReturn(Instant.parse("2026-09-01T01:00:00Z"));
        when(repository.findByUserIdAndIdempotencyKey(7, idempotencyKey))
                .thenReturn(Optional.of(existing));
        ObservationService service = new ObservationService(
                repository,
                tokenService,
                imageStorage,
                PROFILE_PHOTO_STORAGE,
                transactionTemplate,
                challenges,
                mock(PublicCatalogService.class)
        );

        ChallengeAwareResponse<ObservationResponse> response = service.save(
                user,
                idempotencyKey,
                new CreateObservationRequest("unused", 0)
        );

        assertEquals(observationId, response.result().observationId());
        assertTrue(response.challengeUpdates().newlyUnlocked().isEmpty());
        verifyNoInteractions(tokenService, imageStorage, transactionTemplate, challenges);
    }

    private static ObservationMapClusterProjection clusterProjection(
            long count,
            double latitude,
            double longitude
    ) {
        ObservationMapClusterProjection projection = mock(ObservationMapClusterProjection.class);
        when(projection.getObservationCount()).thenReturn(count);
        when(projection.getLatitude()).thenReturn(latitude);
        when(projection.getLongitude()).thenReturn(longitude);
        return projection;
    }

    private static ObservationCollectionObservationProjection collectionObservation(
            UUID observationId,
            Object capturedAt,
            String photoKey,
            boolean isInvisible
    ) {
        ObservationCollectionObservationProjection projection = mock(
                ObservationCollectionObservationProjection.class
        );
        when(projection.getObservationId()).thenReturn(observationId);
        when(projection.getCapturedAt()).thenReturn(capturedAt);
        when(projection.getPhotoKey()).thenReturn(photoKey);
        when(projection.getIsInvisible()).thenReturn(isInvisible);
        return projection;
    }
}
