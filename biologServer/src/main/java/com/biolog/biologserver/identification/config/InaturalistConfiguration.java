package com.biolog.biologserver.identification.config;

import com.biolog.biologserver.identification.localization.KoreanNameCacheEntry;
import com.biolog.biologserver.identification.localization.KoreanNameCacheExpiry;
import com.github.benmanes.caffeine.cache.AsyncCache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Configuration
public class InaturalistConfiguration {
    private static final long MAXIMUM_CACHE_SIZE = 10_000;

    @Bean
    RestClient inaturalistRestClient() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(1));
        requestFactory.setReadTimeout(Duration.ofSeconds(2));

        return RestClient.builder()
                .baseUrl("https://api.inaturalist.org")
                .defaultHeader(HttpHeaders.USER_AGENT, "biolog-server/0.0.1")
                .requestFactory(requestFactory)
                .build();
    }

    @Bean(destroyMethod = "close")
    InaturalistCacheExecutor inaturalistCacheExecutor() {
        return new InaturalistCacheExecutor();
    }

    @Bean
    AsyncCache<String, KoreanNameCacheEntry> koreanSpeciesNameCache(
            InaturalistCacheExecutor executor,
            Ticker koreanNameCacheTicker
    ) {
        return Caffeine.newBuilder()
                .maximumSize(MAXIMUM_CACHE_SIZE)
                .expireAfter(new KoreanNameCacheExpiry())
                .executor(executor.delegate())
                .ticker(koreanNameCacheTicker)
                .buildAsync();
    }

    @Bean
    Ticker koreanNameCacheTicker() {
        return Ticker.systemTicker();
    }

    static final class InaturalistCacheExecutor implements AutoCloseable {
        private final ExecutorService delegate = Executors.newVirtualThreadPerTaskExecutor();

        ExecutorService delegate() {
            return delegate;
        }

        @Override
        public void close() {
            delegate.close();
        }
    }
}
