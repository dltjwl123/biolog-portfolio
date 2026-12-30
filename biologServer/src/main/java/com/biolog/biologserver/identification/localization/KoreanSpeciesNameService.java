package com.biolog.biologserver.identification.localization;

import com.biolog.biologserver.identification.client.InaturalistClient;
import com.biolog.biologserver.identification.client.ScientificNameLookup;
import com.biolog.biologserver.identification.dto.IdentificationResponse;
import com.biolog.biologserver.identification.exception.InaturalistException;
import com.biolog.biologserver.taxonomy.domain.SpeciesNames;

import com.github.benmanes.caffeine.cache.AsyncCache;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import java.util.List;

@Service
public class KoreanSpeciesNameService {
    private static final Logger log = LoggerFactory.getLogger(KoreanSpeciesNameService.class);
    private static final Duration LOCALIZATION_BUDGET = Duration.ofSeconds(6);

    private final AsyncCache<String, KoreanNameCacheEntry> cache;
    private final InaturalistClient inaturalistClient;
    private final InaturalistRequestGate requestGate;
    private final LongSupplier nanoTime;

    @Autowired
    public KoreanSpeciesNameService(
            AsyncCache<String, KoreanNameCacheEntry> cache,
            InaturalistClient inaturalistClient,
            InaturalistRequestGate requestGate
    ) {
        this(cache, inaturalistClient, requestGate, System::nanoTime);
    }

    KoreanSpeciesNameService(
            AsyncCache<String, KoreanNameCacheEntry> cache,
            InaturalistClient inaturalistClient,
            InaturalistRequestGate requestGate,
            LongSupplier nanoTime
    ) {
        this.cache = cache;
        this.inaturalistClient = inaturalistClient;
        this.requestGate = requestGate;
        this.nanoTime = nanoTime;
    }

    public List<IdentificationResponse.Candidate> localize(
            List<IdentificationResponse.Candidate> candidates
    ) {
        long deadlineNanos = nanoTime.getAsLong() + LOCALIZATION_BUDGET.toNanos();
        return candidates.stream()
                .map(candidate -> localize(candidate, deadlineNanos))
                .toList();
    }

    private IdentificationResponse.Candidate localize(
            IdentificationResponse.Candidate candidate,
            long deadlineNanos
    ) {
        String koreanName = findKoreanName(candidate.scientificNameWithoutAuthor(), deadlineNanos);
        return new IdentificationResponse.Candidate(
                candidate.scientificName(),
                candidate.scientificNameWithoutAuthor(),
                koreanName,
                candidate.englishName(),
                com.biolog.biologserver.taxonomy.domain.SpeciesNames.of(
                        koreanName,
                        candidate.englishName(),
                        candidate.scientificNameWithoutAuthor()
                ).speciesName(),
                candidate.commonNames(),
                candidate.score(),
                candidate.images()
        );
    }

    private String findKoreanName(String scientificName, long deadlineNanos) {
        ScientificNameLookup lookup = ScientificNameLookup.from(scientificName);
        String cacheKey = lookup.cacheKey();
        CompletableFuture<KoreanNameCacheEntry> cachedFuture = cache.getIfPresent(cacheKey);
        CompletableFuture<KoreanNameCacheEntry> resultFuture = cachedFuture != null
                ? cachedFuture
                : cache.get(cacheKey, (key, executor) -> CompletableFuture.supplyAsync(
                        () -> load(scientificName, deadlineNanos),
                        executor
                ));

        if (resultFuture.isDone()) {
            try {
                return koreanNameFrom(resultFuture.join());
            } catch (CompletionException exception) {
                log.warn("Failed to read a cached Korean species name.", exception.getCause());
                return null;
            }
        }

        long remainingNanos = deadlineNanos - nanoTime.getAsLong();
        if (remainingNanos <= 0) {
            return null;
        }

        try {
            KoreanNameCacheEntry entry = resultFuture.get(remainingNanos, TimeUnit.NANOSECONDS);
            return koreanNameFrom(entry);
        } catch (TimeoutException exception) {
            return null;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return null;
        } catch (ExecutionException exception) {
            log.warn("Failed to load a Korean species name from iNaturalist.", exception.getCause());
            return null;
        }
    }

    private String koreanNameFrom(KoreanNameCacheEntry entry) {
        return entry != null && entry.status() == KoreanNameCacheEntry.Status.FOUND
                ? entry.koreanName()
                : null;
    }

    private KoreanNameCacheEntry load(String scientificName, long deadlineNanos) {
        if (!requestGate.awaitPermit(deadlineNanos)) {
            return null;
        }

        try {
            return inaturalistClient.findKoreanName(scientificName)
                    .map(result -> KoreanNameCacheEntry.found(
                            result.koreanName(),
                            result.taxonId()
                    ))
                    .orElseGet(KoreanNameCacheEntry::notFound);
        } catch (InaturalistException exception) {
            log.warn("iNaturalist Korean-name lookup failed; using the scientific name.", exception);
            return null;
        }
    }

}
