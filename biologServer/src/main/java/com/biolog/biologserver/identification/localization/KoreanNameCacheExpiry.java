package com.biolog.biologserver.identification.localization;

import com.github.benmanes.caffeine.cache.Expiry;

import java.time.Duration;

public class KoreanNameCacheExpiry implements Expiry<String, KoreanNameCacheEntry> {
    private static final long NOT_FOUND_TTL_NANOS = Duration.ofDays(1).toNanos();

    @Override
    public long expireAfterCreate(
            String key,
            KoreanNameCacheEntry value,
            long currentTime
    ) {
        return value.status() == KoreanNameCacheEntry.Status.FOUND
                ? Long.MAX_VALUE : NOT_FOUND_TTL_NANOS;
    }

    @Override
    public long expireAfterUpdate(
            String key,
            KoreanNameCacheEntry value,
            long currentTime,
            long currentDuration
    ) {
        return expireAfterCreate(key, value, currentTime);
    }

    @Override
    public long expireAfterRead(
            String key,
            KoreanNameCacheEntry value,
            long currentTime,
            long currentDuration
    ) {
        return currentDuration;
    }
}
