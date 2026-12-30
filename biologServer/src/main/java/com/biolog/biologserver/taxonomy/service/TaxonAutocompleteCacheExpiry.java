package com.biolog.biologserver.taxonomy.service;

import com.biolog.biologserver.taxonomy.dto.TaxonResponse;
import com.github.benmanes.caffeine.cache.Expiry;

import java.time.Duration;
import java.util.List;

final class TaxonAutocompleteCacheExpiry implements Expiry<String, List<TaxonResponse>> {
    private static final long EMPTY_RESULT_TTL_NANOS = Duration.ofMinutes(10).toNanos();

    @Override
    public long expireAfterCreate(String key, List<TaxonResponse> value, long currentTime) {
        return value.isEmpty() ? EMPTY_RESULT_TTL_NANOS : Long.MAX_VALUE;
    }

    @Override
    public long expireAfterUpdate(
            String key, List<TaxonResponse> value, long currentTime, long currentDuration
    ) {
        return expireAfterCreate(key, value, currentTime);
    }

    @Override
    public long expireAfterRead(
            String key, List<TaxonResponse> value, long currentTime, long currentDuration
    ) {
        return currentDuration;
    }
}
