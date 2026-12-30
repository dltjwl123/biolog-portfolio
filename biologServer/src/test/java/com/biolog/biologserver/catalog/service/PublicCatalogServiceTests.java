package com.biolog.biologserver.catalog.service;

import com.biolog.biologserver.catalog.dto.PublicCatalogResponse;
import com.biolog.biologserver.catalog.dto.PublicCatalogSpeciesResponse;
import com.biolog.biologserver.catalog.repository.PublicCatalogObservationRow;
import com.biolog.biologserver.catalog.repository.PublicCatalogRepository;
import com.biolog.biologserver.catalog.repository.PublicCatalogSpeciesRow;
import com.biolog.biologserver.storage.service.ObservationImageStorage;

import com.github.benmanes.caffeine.cache.Ticker;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PublicCatalogServiceTests {
    @Test
    void invalidatesPrivateSpeciesSnapshotOnlyAfterCommit() {
        PublicCatalogRepository repository = mock(PublicCatalogRepository.class);
        when(repository.findAllSpecies()).thenReturn(List.of(
                species("단풍나무", null, "Acer palmatum", 1, null)
        ));
        PublicCatalogService service = new PublicCatalogService(repository,
                mock(ObservationImageStorage.class));
        assertEquals(1, service.findCatalog(20, null, null).entries().size());

        TransactionSynchronizationManager.initSynchronization();
        try {
            when(repository.findAllSpecies()).thenReturn(List.of());
            service.invalidateCacheAfterCommit();
            assertEquals(1, service.findCatalog(20, null, null).entries().size());
            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(TransactionSynchronization::afterCommit);
            assertEquals(0, service.findCatalog(20, null, null).entries().size());
            verify(repository, times(2)).findAllSpecies();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void retainsCatalogSnapshotOnRollback() {
        PublicCatalogRepository repository = mock(PublicCatalogRepository.class);
        when(repository.findAllSpecies()).thenReturn(List.of());
        PublicCatalogService service = new PublicCatalogService(repository,
                mock(ObservationImageStorage.class));
        service.findCatalog(20, null, null);
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.invalidateCacheAfterCommit();
            TransactionSynchronizationManager.getSynchronizations().forEach(
                    synchronization -> synchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK)
            );
            service.findCatalog(20, null, null);
            verify(repository).findAllSpecies();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void sortsAndPagesCachedCatalogWithoutReloadingDatabase() {
        PublicCatalogRepository repository = mock(PublicCatalogRepository.class);
        ObservationImageStorage imageStorage = mock(ObservationImageStorage.class);
        when(repository.findAllSpecies()).thenReturn(List.of(
                species(null, null, "Abelia alba", 1, null),
                species("제비꽃", "Violet", "Viola mandshurica", 2, null),
                species(null, "Zulu", "Zingiber officinale", 1, null),
                species("민들레", "Dandelion", "Taraxacum officinale", 3, "dandelion.jpg")
        ));
        when(imageStorage.createSavedImageReadUrl("dandelion.jpg"))
                .thenReturn(URI.create("https://images.example/dandelion.jpg"));
        PublicCatalogService service = new PublicCatalogService(repository, imageStorage);

        PublicCatalogResponse firstPage = service.findCatalog(2, null, "");
        PublicCatalogResponse secondPage = service.findCatalog(
                2,
                firstPage.nextCursor(),
                ""
        );

        assertEquals(List.of("민들레", "제비꽃"), firstPage.entries().stream()
                .map(entry -> entry.speciesName())
                .toList());
        assertEquals("https://images.example/dandelion.jpg",
                firstPage.entries().getFirst().representativeImageUrl());
        assertNotNull(firstPage.nextCursor());
        assertEquals(List.of("Zulu", "Abelia alba"), secondPage.entries().stream()
                .map(entry -> entry.speciesName())
                .toList());
        assertNull(secondPage.nextCursor());
        verify(repository, times(1)).findAllSpecies();
    }

    @Test
    void refreshesCatalogSnapshotAfterRefreshInterval() {
        PublicCatalogRepository repository = mock(PublicCatalogRepository.class);
        AtomicLong tickerNanos = new AtomicLong();
        Ticker ticker = tickerNanos::get;
        Executor directExecutor = Runnable::run;
        when(repository.findAllSpecies())
                .thenReturn(List.of(species("민들레", null, "Taraxacum officinale", 1, null)))
                .thenReturn(List.of(species("제비꽃", null, "Viola mandshurica", 1, null)));
        PublicCatalogService service = new PublicCatalogService(
                repository,
                mock(ObservationImageStorage.class),
                ticker,
                directExecutor
        );

        assertEquals(
                "민들레",
                service.findCatalog(20, null, "").entries().getFirst().speciesName()
        );
        tickerNanos.addAndGet(Duration.ofSeconds(31).toNanos());
        service.findCatalog(20, null, "");
        assertEquals(
                "제비꽃",
                service.findCatalog(20, null, "").entries().getFirst().speciesName()
        );
        verify(repository, times(2)).findAllSpecies();
    }

    @Test
    void filtersCachedCatalogByAnySpeciesNameAndKeepsPaginationOrder() {
        PublicCatalogRepository repository = mock(PublicCatalogRepository.class);
        when(repository.findAllSpecies()).thenReturn(List.of(
                species("개나리", "Korean forsythia", "Forsythia koreana", 1, null),
                species("개망초", "Annual fleabane", "Erigeron annuus", 1, null),
                species("민들레", "Dandelion", "Taraxacum officinale", 1, null),
                species(null, "Dog rose", "Rosa canina", 1, null)
        ));
        PublicCatalogService service = new PublicCatalogService(
                repository,
                mock(ObservationImageStorage.class)
        );

        PublicCatalogResponse firstPage = service.findCatalog(1, null, " 개 ");
        PublicCatalogResponse secondPage = service.findCatalog(
                1,
                firstPage.nextCursor(),
                "개"
        );
        PublicCatalogResponse englishMatch = service.findCatalog(20, null, "DOG");
        PublicCatalogResponse scientificMatch = service.findCatalog(20, null, "CANINA");

        assertEquals(List.of("개나리"), firstPage.entries().stream()
                .map(entry -> entry.speciesName())
                .toList());
        assertNotNull(firstPage.nextCursor());
        assertEquals(List.of("개망초"), secondPage.entries().stream()
                .map(entry -> entry.speciesName())
                .toList());
        assertNull(secondPage.nextCursor());
        assertEquals(List.of("Dog rose"), englishMatch.entries().stream()
                .map(entry -> entry.speciesName())
                .toList());
        assertEquals(List.of("Dog rose"), scientificMatch.entries().stream()
                .map(entry -> entry.speciesName())
                .toList());
        verify(repository, times(1)).findAllSpecies();
    }

    @Test
    void rejectsInvalidLimitAndCatalogCursor() {
        PublicCatalogService service = new PublicCatalogService(
                mock(PublicCatalogRepository.class),
                mock(ObservationImageStorage.class)
        );

        ResponseStatusException invalidLimit = assertThrows(
                ResponseStatusException.class,
                () -> service.findCatalog(21, null, "")
        );
        ResponseStatusException invalidCursor = assertThrows(
                ResponseStatusException.class,
                () -> service.findCatalog(20, "not-a-valid-cursor", "")
        );
        ResponseStatusException invalidSearchName = assertThrows(
                ResponseStatusException.class,
                () -> service.findCatalog(20, null, "가".repeat(256))
        );

        assertEquals(HttpStatus.BAD_REQUEST, invalidLimit.getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, invalidCursor.getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, invalidSearchName.getStatusCode());
    }

    @Test
    void returnsPublicSpeciesSummaryAndObservations() {
        PublicCatalogRepository repository = mock(PublicCatalogRepository.class);
        ObservationImageStorage imageStorage = mock(ObservationImageStorage.class);
        String normalizedScientificName = "taraxacum officinale";
        when(repository.findAllSpecies()).thenReturn(List.of(
                species("민들레", "Dandelion", "Taraxacum officinale", 2, "dandelion.jpg")
        ));
        UUID observationId = UUID.randomUUID();
        Instant capturedAt = Instant.parse("2026-08-03T01:00:00Z");
        PublicCatalogObservationRow observation = new PublicCatalogObservationRow(
                observationId,
                capturedAt,
                "observation.jpg"
        );
        when(repository.findSpeciesObservations(normalizedScientificName, null, null, 21))
                .thenReturn(List.of(observation));
        when(imageStorage.createSavedImageReadUrl("dandelion.jpg"))
                .thenReturn(URI.create("https://images.example/dandelion.jpg"));
        when(imageStorage.createSavedImageReadUrl("observation.jpg"))
                .thenReturn(URI.create("https://images.example/observation.jpg"));
        PublicCatalogService service = new PublicCatalogService(repository, imageStorage);

        PublicCatalogSpeciesResponse response = service.findSpecies(
                " Taraxacum OFFICINALE ",
                null
        );

        assertEquals("민들레", response.speciesName());
        assertEquals(2L, response.observationCount());
        assertEquals(observationId, response.observations().getFirst().observationId());
        assertEquals(capturedAt, response.observations().getFirst().capturedAt());
        assertNull(response.nextCursor());
        verify(repository).findSpeciesObservations(normalizedScientificName, null, null, 21);
    }

    @Test
    void usesNonNullCursorQueryForNextSpeciesPage() {
        PublicCatalogRepository repository = mock(PublicCatalogRepository.class);
        String normalizedScientificName = "viola mandshurica";
        when(repository.findAllSpecies()).thenReturn(List.of(
                species("제비꽃", "Violet", "Viola mandshurica", 21, null)
        ));
        Instant firstCapturedAt = Instant.parse("2026-08-22T01:00:00Z");
        List<PublicCatalogObservationRow> queried = IntStream.range(0, 21)
                .mapToObj(index -> new PublicCatalogObservationRow(
                        new UUID(0, index + 1L),
                        firstCapturedAt.minusSeconds(index),
                        null
                ))
                .toList();
        PublicCatalogObservationRow nextObservation = queried.get(20);
        Instant cursorCapturedAt = firstCapturedAt.minusSeconds(19);
        UUID cursorObservationId = new UUID(0, 20L);
        when(repository.findSpeciesObservations(normalizedScientificName, null, null, 21))
                .thenReturn(queried);
        when(repository.findSpeciesObservations(
                normalizedScientificName,
                cursorCapturedAt,
                cursorObservationId,
                21
        )).thenReturn(List.of(nextObservation));
        PublicCatalogService service = new PublicCatalogService(
                repository,
                mock(ObservationImageStorage.class)
        );

        PublicCatalogSpeciesResponse firstPage = service.findSpecies(
                "Viola mandshurica",
                null
        );
        PublicCatalogSpeciesResponse secondPage = service.findSpecies(
                "Viola mandshurica",
                firstPage.nextCursor()
        );

        assertEquals(20, firstPage.observations().size());
        assertNotNull(firstPage.nextCursor());
        assertEquals(
                nextObservation.observationId(),
                secondPage.observations().getFirst().observationId()
        );
        assertNull(secondPage.nextCursor());
        verify(repository).findSpeciesObservations(
                normalizedScientificName,
                cursorCapturedAt,
                cursorObservationId,
                21
        );
    }

    @Test
    void returnsNotFoundForSpeciesWithoutPublicObservations() {
        PublicCatalogRepository repository = mock(PublicCatalogRepository.class);
        when(repository.findAllSpecies()).thenReturn(List.of());
        PublicCatalogService service = new PublicCatalogService(
                repository,
                mock(ObservationImageStorage.class)
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.findSpecies("Missing species", null)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    private static PublicCatalogSpeciesRow species(
            String koreanName,
            String englishName,
            String scientificName,
            long observationCount,
            String photoKey
    ) {
        String speciesName = koreanName != null
                ? koreanName
                : englishName != null ? englishName : scientificName;
        return new PublicCatalogSpeciesRow(
                koreanName,
                englishName,
                speciesName,
                scientificName,
                scientificName.toLowerCase(),
                observationCount,
                Instant.parse("2026-08-01T01:00:00Z"),
                Instant.parse("2026-08-03T01:00:00Z"),
                photoKey
        );
    }
}
