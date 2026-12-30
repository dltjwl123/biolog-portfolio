package com.biolog.biologserver.taxonomy.service;

import com.biolog.biologserver.identification.client.InaturalistClient;
import com.biolog.biologserver.identification.client.dto.InaturalistTaxaResponse;
import com.biolog.biologserver.identification.exception.InaturalistException;
import com.biolog.biologserver.identification.localization.InaturalistRequestGate;
import com.github.benmanes.caffeine.cache.Cache;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TaxonCacheTests {
    @Test
    void reusesSearchAndDetailCachesAfterThirtyOneDaysDuringAnOutage() {
        TestContext context = new TestContext();
        when(context.client.autocomplete("소나", "ko", 10)).thenReturn(List.of(taxon(1)));
        when(context.client.findByIds(List.of(1L), "en")).thenReturn(List.of(taxon(1)));
        var expected = context.service.autocomplete("소나");
        context.advance(Duration.ofDays(31));
        when(context.client.autocomplete(anyString(), eq("ko"), eq(10)))
                .thenThrow(new InaturalistException("unavailable"));
        when(context.client.findByIds(anyList(), anyString()))
                .thenThrow(new InaturalistException("unavailable"));
        clearInvocations(context.client, context.gate);

        assertEquals(expected, context.service.autocomplete(" 소나 "));
        assertEquals(expected.results().getFirst(), context.service.requireActiveSpecies(1));
        verifyNoInteractions(context.client, context.gate);
    }

    @Test
    void expiresEmptySearchTenMinutesAfterWriteWithoutExtendingOnRead() {
        TestContext context = new TestContext();
        when(context.client.autocomplete("소나", "ko", 10))
                .thenReturn(List.of()).thenReturn(List.of(taxon(1)));
        when(context.client.findByIds(List.of(1L), "en")).thenReturn(List.of(taxon(1)));

        assertTrue(context.service.autocomplete("소나").results().isEmpty());
        context.advance(Duration.ofMinutes(9));
        assertTrue(context.service.autocomplete("소나").results().isEmpty());
        verify(context.client, times(1)).autocomplete("소나", "ko", 10);
        context.advance(Duration.ofMinutes(1));
        assertEquals(1, context.service.autocomplete("소나").results().size());
        context.advance(Duration.ofDays(31));
        assertEquals(1, context.service.autocomplete("소나").results().size());
        verify(context.client, times(2)).autocomplete("소나", "ko", 10);
    }

    @ParameterizedTest
    @ValueSource(strings = {"search", "english", "timeout"})
    void doesNotCacheFailedSearchesOrPartialResults(String failureStage) {
        TestContext context = new TestContext();
        InaturalistException failure = new InaturalistException(
                "unavailable", new SocketTimeoutException("timeout")
        );
        if (failureStage.equals("english")) {
            when(context.client.autocomplete("소나", "ko", 10)).thenReturn(List.of(taxon(1)));
            when(context.client.findByIds(List.of(1L), "en")).thenThrow(failure);
        } else {
            when(context.client.autocomplete("소나", "ko", 10)).thenThrow(
                    failureStage.equals("timeout") ? failure : new InaturalistException("unavailable")
            );
        }

        for (int i = 0; i < 2; i++) {
            ResponseStatusException error = assertThrows(
                    ResponseStatusException.class, () -> context.service.autocomplete("소나")
            );
            assertEquals(502, error.getStatusCode().value());
        }
        verify(context.client, times(2)).autocomplete("소나", "ko", 10);
        assertEquals(0, context.cache("autocompleteCache").estimatedSize());
        assertEquals(0, context.cache("taxonCache").estimatedSize());
    }

    @Test
    void doesNotCacheMissingSpecies() {
        TestContext context = new TestContext();
        when(context.client.findByIds(List.of(1L), "ko")).thenReturn(List.of());
        for (int i = 0; i < 2; i++) {
            assertThrows(ResponseStatusException.class, () -> context.service.requireActiveSpecies(1));
        }
        verify(context.client, times(2)).findByIds(List.of(1L), "ko");
        assertEquals(0, context.cache("taxonCache").estimatedSize());
    }

    @Test
    void limitsSearchCacheIncludingEmptyResultsAndReloadsAnEvictedQuery() {
        TestContext context = new TestContext();
        when(context.client.autocomplete(anyString(), eq("ko"), eq(10)))
                .thenAnswer(invocation -> {
                    int id = Integer.parseInt(invocation.getArgument(0, String.class));
                    return id % 2 == 0 ? List.of() : List.of(taxon(id));
                });
        for (int i = 1; i <= 2_001; i++) {
            context.service.autocomplete(Integer.toString(i));
        }
        Cache<?, ?> cache = context.cache("autocompleteCache");
        cache.cleanUp();
        assertTrue(cache.estimatedSize() <= 2_000);
        assertTrue(cache.asMap().values().stream().anyMatch(value -> value instanceof List<?> list && list.isEmpty()));
        String evicted = IntStream.rangeClosed(1, 2_001).mapToObj(Integer::toString)
                .filter(key -> !cache.asMap().containsKey(key)).findFirst().orElseThrow();

        context.service.autocomplete(evicted);
        verify(context.client, times(2)).autocomplete(evicted, "ko", 10);
    }

    @Test
    void limitsDetailCacheAndReloadsAnEvictedSpecies() {
        TestContext context = new TestContext();
        when(context.client.findByIds(anyList(), anyString())).thenAnswer(invocation -> {
            List<Long> ids = invocation.getArgument(0);
            return List.of(taxon(ids.getFirst()));
        });
        for (long i = 1; i <= 10_001; i++) {
            context.service.requireActiveSpecies(i);
        }
        Cache<?, ?> cache = context.cache("taxonCache");
        cache.cleanUp();
        assertTrue(cache.estimatedSize() <= 10_000);
        long evicted = LongStream.rangeClosed(1, 10_001)
                .filter(id -> !cache.asMap().containsKey(id)).findFirst().orElseThrow();

        assertEquals(evicted, context.service.requireActiveSpecies(evicted).taxonId());
        verify(context.client, times(2)).findByIds(List.of(evicted), "ko");
        verify(context.client, times(2)).findByIds(List.of(evicted), "en");
    }

    private static InaturalistTaxaResponse.Taxon taxon(long id) {
        return new InaturalistTaxaResponse.Taxon(
                id, "Pinus densiflora", "species", true, "소나무", null, List.of(47126L)
        );
    }

    private static final class TestContext {
        private final AtomicLong nanoTime = new AtomicLong();
        private final InaturalistClient client = mock(InaturalistClient.class);
        private final InaturalistRequestGate gate = mock(InaturalistRequestGate.class);
        private final TaxonService service = new TaxonService(client, gate, nanoTime::get);

        private TestContext() {
            when(gate.awaitPermit(anyLong())).thenReturn(true);
        }

        private void advance(Duration duration) {
            nanoTime.addAndGet(duration.toNanos());
        }

        private Cache<?, ?> cache(String name) {
            if (ReflectionTestUtils.getField(service, name) instanceof Cache<?, ?> cache) {
                return cache;
            }
            throw new AssertionError("Missing cache: " + name);
        }
    }
}
