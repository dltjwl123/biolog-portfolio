package com.biolog.biologserver.identification.config;

import com.biolog.biologserver.identification.client.InaturalistClient;
import com.biolog.biologserver.identification.client.ScientificNameLookup;
import com.biolog.biologserver.identification.dto.IdentificationResponse;
import com.biolog.biologserver.identification.localization.InaturalistRequestGate;
import com.biolog.biologserver.identification.localization.KoreanNameCacheEntry;
import com.biolog.biologserver.identification.localization.KoreanSpeciesNameService;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InaturalistConfigurationTests {
    @Test
    void boundsTheProductionKoreanNameCacheIncludingMissingNamesAndReloadsEvictedEntries() {
        try (var executor = new InaturalistConfiguration.InaturalistCacheExecutor()) {
            var cache = new InaturalistConfiguration().koreanSpeciesNameCache(executor, () -> 0L);
            for (int i = 1; i <= 10_001; i++) {
                String key = ScientificNameLookup.from("Species " + i).cacheKey();
                KoreanNameCacheEntry entry = i % 2 == 0
                        ? KoreanNameCacheEntry.notFound() : KoreanNameCacheEntry.found("종 이름", i);
                cache.put(key, CompletableFuture.completedFuture(entry));
            }
            var synchronous = cache.synchronous();
            synchronous.cleanUp();
            assertTrue(synchronous.estimatedSize() <= 10_000);
            assertTrue(synchronous.asMap().values().stream()
                    .anyMatch(entry -> entry.status() == KoreanNameCacheEntry.Status.NOT_FOUND));
            String evictedName = IntStream.rangeClosed(1, 10_001).mapToObj(i -> "Species " + i)
                    .filter(name -> !synchronous.asMap().containsKey(ScientificNameLookup.from(name).cacheKey()))
                    .findFirst().orElseThrow();
            InaturalistClient client = mock(InaturalistClient.class);
            InaturalistRequestGate gate = mock(InaturalistRequestGate.class);
            when(gate.awaitPermit(anyLong())).thenReturn(true);
            when(client.findKoreanName(evictedName))
                    .thenReturn(Optional.of(new InaturalistClient.KoreanNameResult(123, "복원된 이름")));
            var service = new KoreanSpeciesNameService(cache, client, gate);
            var candidate = new IdentificationResponse.Candidate(
                    evictedName, evictedName, null, null, evictedName, List.of(), 0.9
            );

            assertEquals("복원된 이름", service.localize(List.of(candidate)).getFirst().koreanName());
            verify(client).findKoreanName(evictedName);
        }
    }

    @Test
    void appliesTheNewExpirationPolicyWhenAnEntryChangesBetweenFoundAndMissing() {
        AtomicLong nanoTime = new AtomicLong();
        try (var executor = new InaturalistConfiguration.InaturalistCacheExecutor()) {
            var cache = new InaturalistConfiguration().koreanSpeciesNameCache(executor, nanoTime::get)
                    .synchronous();
            cache.put("found", KoreanNameCacheEntry.found("소나무", 1));
            cache.put("missing", KoreanNameCacheEntry.notFound());
            nanoTime.addAndGet(Duration.ofHours(23).toNanos());
            cache.put("found", KoreanNameCacheEntry.notFound());
            cache.put("missing", KoreanNameCacheEntry.found("소나무", 1));

            nanoTime.addAndGet(Duration.ofHours(23).toNanos());
            assertNotNull(cache.getIfPresent("found"));
            nanoTime.addAndGet(Duration.ofHours(1).toNanos());
            assertNull(cache.getIfPresent("found"));
            nanoTime.addAndGet(Duration.ofDays(31).toNanos());
            assertEquals(KoreanNameCacheEntry.found("소나무", 1), cache.getIfPresent("missing"));
        }
    }
}
