package com.biolog.biologserver.identification.localization;

import com.biolog.biologserver.identification.client.InaturalistClient;
import com.biolog.biologserver.identification.client.ScientificNameLookup;
import com.biolog.biologserver.identification.dto.IdentificationResponse;
import com.biolog.biologserver.identification.exception.InaturalistException;

import com.github.benmanes.caffeine.cache.AsyncCache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KoreanSpeciesNameServiceTests {
    @Test
    void reusesCachedKoreanName() {
        TestContext context = new TestContext(Runnable::run);
        when(context.client.findKoreanName("Acer palmatum")).thenReturn(Optional.of(
                new InaturalistClient.KoreanNameResult(72598, "단풍나무")
        ));

        assertEquals("단풍나무", context.localizeOne().koreanName());
        assertEquals("단풍나무", context.localizeOne().koreanName());

        verify(context.client, times(1)).findKoreanName("Acer palmatum");
    }

    @Test
    void retainsFoundEntriesBeyondThirtyDaysAndExpiresOnlyNotFoundEntries() {
        TestContext foundContext = new TestContext(Runnable::run);
        when(foundContext.client.findKoreanName("Acer palmatum"))
                .thenReturn(Optional.of(new InaturalistClient.KoreanNameResult(72598, "단풍나무")))
                .thenThrow(new InaturalistException("unavailable"));
        foundContext.localizeOne();
        foundContext.advance(Duration.ofDays(29));
        assertEquals("단풍나무", foundContext.localizeOne().koreanName());
        verify(foundContext.client, times(1)).findKoreanName("Acer palmatum");
        foundContext.advance(Duration.ofDays(2));
        assertEquals("단풍나무", foundContext.localizeOne().koreanName());
        verify(foundContext.client, times(1)).findKoreanName("Acer palmatum");

        TestContext missingContext = new TestContext(Runnable::run);
        when(missingContext.client.findKoreanName("Acer palmatum")).thenReturn(Optional.empty());
        assertNull(missingContext.localizeOne().koreanName());
        missingContext.advance(Duration.ofHours(23));
        assertNull(missingContext.localizeOne().koreanName());
        verify(missingContext.client, times(1)).findKoreanName("Acer palmatum");
        missingContext.advance(Duration.ofHours(2));
        assertNull(missingContext.localizeOne().koreanName());
        verify(missingContext.client, times(2)).findKoreanName("Acer palmatum");
    }

    @Test
    void doesNotCacheLookupFailures() {
        TestContext context = new TestContext(Runnable::run);
        when(context.client.findKoreanName("Acer palmatum"))
                .thenThrow(new InaturalistException("unavailable"));

        assertNull(context.localizeOne().koreanName());
        assertNull(context.localizeOne().koreanName());

        verify(context.client, times(2)).findKoreanName("Acer palmatum");
    }

    @Test
    void mergesConcurrentLoadsForTheSameScientificName() throws Exception {
        try (ExecutorService cacheExecutor = Executors.newVirtualThreadPerTaskExecutor();
             ExecutorService callerExecutor = Executors.newVirtualThreadPerTaskExecutor()) {
            TestContext context = new TestContext(cacheExecutor);
            CountDownLatch lookupStarted = new CountDownLatch(1);
            CountDownLatch releaseLookup = new CountDownLatch(1);
            when(context.client.findKoreanName("Acer palmatum")).thenAnswer(invocation -> {
                lookupStarted.countDown();
                assertTrue(releaseLookup.await(2, TimeUnit.SECONDS));
                return Optional.of(new InaturalistClient.KoreanNameResult(72598, "단풍나무"));
            });

            CompletableFuture<IdentificationResponse.Candidate> first = CompletableFuture.supplyAsync(
                    context::localizeOne,
                    callerExecutor
            );
            assertTrue(lookupStarted.await(2, TimeUnit.SECONDS));
            CompletableFuture<IdentificationResponse.Candidate> second = CompletableFuture.supplyAsync(
                    context::localizeOne,
                    callerExecutor
            );
            releaseLookup.countDown();

            assertEquals("단풍나무", first.get(2, TimeUnit.SECONDS).koreanName());
            assertEquals("단풍나무", second.get(2, TimeUnit.SECONDS).koreanName());
            verify(context.client, times(1)).findKoreanName("Acer palmatum");
        }
    }

    @Test
    void normalizesWhitespaceAndCaseForCacheKey() {
        assertEquals(
                "Acer palmatum",
                ScientificNameLookup.from("  Acer   palmatum  ").query()
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"Hydrangea spp.", "Hydrangea sp.", "Hydrangea spp", "Hydrangea sp"})
    void localizesUnspecifiedSpeciesUsingTheGenusWithoutChangingTheOriginalName(String scientificName) {
        TestContext context = new TestContext(Runnable::run);
        when(context.client.findKoreanName(scientificName))
                .thenReturn(Optional.of(new InaturalistClient.KoreanNameResult(83157, "수국속")));
        IdentificationResponse.Candidate candidate = new IdentificationResponse.Candidate(
                scientificName, scientificName, null, "Hydrangea", "Hydrangea", List.of("Hydrangea"), 0.9
        );

        IdentificationResponse.Candidate localized = context.service.localize(List.of(candidate)).getFirst();

        assertEquals("수국속", localized.koreanName());
        assertEquals("수국속", localized.speciesName());
        assertEquals(scientificName, localized.scientificName());
        assertEquals(scientificName, localized.scientificNameWithoutAuthor());
        verify(context.client).findKoreanName(scientificName);
    }

    @Test
    void reusesTheGenusCacheAcrossUnspecifiedSpeciesSpellings() {
        TestContext context = new TestContext(Runnable::run);
        when(context.client.findKoreanName("Hydrangea spp."))
                .thenReturn(Optional.of(new InaturalistClient.KoreanNameResult(83157, "수국속")));
        for (String scientificName : List.of("Hydrangea spp.", " Hydrangea   spp. ", "hydrangea sp.")) {
            IdentificationResponse.Candidate candidate = new IdentificationResponse.Candidate(
                    scientificName, scientificName, null, "Hydrangea", "Hydrangea", List.of(), 0.9
            );
            assertEquals("수국속", context.service.localize(List.of(candidate)).getFirst().speciesName());
        }
        verify(context.client, times(1)).findKoreanName("Hydrangea spp.");
    }

    @Test
    void doesNotReuseAnUnrestrictedLookupForAnExplicitTaxonomicRank() {
        TestContext context = new TestContext(Runnable::run);
        when(context.client.findKoreanName("Hydrangea"))
                .thenReturn(Optional.of(new InaturalistClient.KoreanNameResult(1530243, "다른 분류명")));
        when(context.client.findKoreanName("Hydrangea spp."))
                .thenReturn(Optional.of(new InaturalistClient.KoreanNameResult(83157, "수국속")));
        for (String scientificName : List.of("Hydrangea", "Hydrangea spp.")) {
            IdentificationResponse.Candidate candidate = new IdentificationResponse.Candidate(
                    scientificName, scientificName, null, "Hydrangea", "Hydrangea", List.of(), 0.9
            );
            String expectedName = scientificName.equals("Hydrangea") ? "다른 분류명" : "수국속";
            assertEquals(expectedName, context.service.localize(List.of(candidate)).getFirst().speciesName());
        }
        verify(context.client).findKoreanName("Hydrangea");
        verify(context.client).findKoreanName("Hydrangea spp.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Hydrangea macrophylla", "Hydrangea cf. macrophylla", "Hydrangea sp. nov.", "Rosaceae"})
    void doesNotShortenOtherScientificNames(String scientificName) {
        assertEquals(scientificName, ScientificNameLookup.from(scientificName).query());
    }

    @Test
    void preservesReferencePhotosWhenLocalizingNames() {
        TestContext context = new TestContext(Runnable::run);
        when(context.client.findKoreanName("Acer palmatum"))
                .thenReturn(Optional.of(new InaturalistClient.KoreanNameResult(72598, "단풍나무")));
        var image = new IdentificationResponse.CandidateImage(
                "https://photos.test/s.jpg", "https://photos.test/o.jpg", "Botanist", "CC BY-SA", "Credit"
        );
        var candidate = new IdentificationResponse.Candidate("Acer palmatum", "Acer palmatum",
                null, "Japanese maple", "Japanese maple", List.of(), 0.8, List.of(image));
        var localized = context.service.localize(List.of(candidate)).getFirst();
        assertEquals("단풍나무", localized.speciesName());
        assertEquals(List.of(image), localized.images());
    }

    private static final class TestContext {
        private final AtomicLong nanoTime = new AtomicLong();
        private final InaturalistClient client = mock(InaturalistClient.class);
        private final InaturalistRequestGate requestGate = mock(InaturalistRequestGate.class);
        private final KoreanSpeciesNameService service;

        private TestContext(java.util.concurrent.Executor executor) {
            AsyncCache<String, KoreanNameCacheEntry> cache = Caffeine.newBuilder()
                    .maximumSize(10_000)
                    .expireAfter(new KoreanNameCacheExpiry())
                    .executor(executor)
                    .ticker(nanoTime::get)
                    .buildAsync();
            when(requestGate.awaitPermit(anyLong())).thenReturn(true);
            service = new KoreanSpeciesNameService(
                    cache,
                    client,
                    requestGate,
                    nanoTime::get
            );
        }

        private IdentificationResponse.Candidate localizeOne() {
            IdentificationResponse.Candidate candidate = new IdentificationResponse.Candidate(
                    "Acer palmatum Thunb.",
                    "Acer palmatum",
                    null,
                    "Japanese maple",
                    "Japanese maple",
                    List.of("Japanese maple"),
                    0.91
            );
            return service.localize(List.of(candidate)).getFirst();
        }

        private void advance(Duration duration) {
            nanoTime.addAndGet(duration.toNanos());
        }
    }
}
