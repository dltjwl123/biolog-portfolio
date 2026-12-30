package com.biolog.biologserver.catalog.service;

import com.biolog.biologserver.catalog.dto.PublicCatalogEntryResponse;
import com.biolog.biologserver.catalog.dto.PublicCatalogObservationResponse;
import com.biolog.biologserver.catalog.dto.PublicCatalogResponse;
import com.biolog.biologserver.catalog.dto.PublicCatalogSpeciesResponse;
import com.biolog.biologserver.catalog.repository.PublicCatalogObservationRow;
import com.biolog.biologserver.catalog.repository.PublicCatalogRepository;
import com.biolog.biologserver.catalog.repository.PublicCatalogSpeciesRow;
import com.biolog.biologserver.storage.service.ObservationImageStorage;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;
import com.github.benmanes.caffeine.cache.Ticker;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.Collator;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;

@Service
public class PublicCatalogService {
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 20;

    private static final int PAGE_QUERY_INCREMENT = 1;
    private static final int MAX_CURSOR_LENGTH = 1_024;
    private static final int MAX_SCIENTIFIC_NAME_LENGTH = 255;
    private static final int MAX_SORT_NAME_LENGTH = 255;
    private static final int MAX_SEARCH_NAME_LENGTH = 255;
    private static final String CATALOG_CACHE_KEY = "public-catalog";
    private static final Duration CACHE_REFRESH_INTERVAL = Duration.ofSeconds(30);
    private static final Duration CACHE_EXPIRATION = Duration.ofMinutes(2);

    private final PublicCatalogRepository repository;
    private final ObservationImageStorage imageStorage;
    private final LoadingCache<String, CatalogSnapshot> catalogCache;

    @Autowired
    public PublicCatalogService(
            PublicCatalogRepository repository,
            ObservationImageStorage imageStorage
    ) {
        this(
                repository,
                imageStorage,
                Ticker.systemTicker(),
                ForkJoinPool.commonPool()
        );
    }

    public void invalidateCache() {
        catalogCache.invalidate(CATALOG_CACHE_KEY);
    }

    public void invalidateCacheAfterCommit() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            invalidateCache();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                invalidateCache();
            }
        });
    }

    PublicCatalogService(
            PublicCatalogRepository repository,
            ObservationImageStorage imageStorage,
            Ticker ticker,
            Executor cacheExecutor
    ) {
        this.repository = repository;
        this.imageStorage = imageStorage;
        this.catalogCache = Caffeine.newBuilder()
                .maximumSize(1)
                .refreshAfterWrite(CACHE_REFRESH_INTERVAL)
                .expireAfterWrite(CACHE_EXPIRATION)
                .ticker(ticker)
                .executor(cacheExecutor)
                .build(ignored -> loadCatalogSnapshot());
    }

    @Transactional(readOnly = true)
    public PublicCatalogResponse findCatalog(
            int requestedLimit,
            String encodedCursor,
            String requestedSearchName
    ) {
        int limit = validateLimit(requestedLimit);
        CatalogCursor cursor = decodeCatalogCursor(encodedCursor);
        String searchName = normalizeSearchName(requestedSearchName);
        CatalogSnapshot snapshot = catalogCache.get(CATALOG_CACHE_KEY);
        int startIndex = findStartIndex(snapshot.entries(), cursor);
        List<CachedCatalogEntry> queried = new ArrayList<>(limit + PAGE_QUERY_INCREMENT);
        for (int index = startIndex;
                index < snapshot.entries().size()
                        && queried.size() < limit + PAGE_QUERY_INCREMENT;
                index++) {
            CachedCatalogEntry entry = snapshot.entries().get(index);
            if (matchesSearchName(entry, searchName)) {
                queried.add(entry);
            }
        }
        boolean hasNextPage = queried.size() > limit;
        List<CachedCatalogEntry> page = hasNextPage
                ? queried.subList(0, limit)
                : queried;
        List<PublicCatalogEntryResponse> entries = page.stream()
                .map(this::toEntryResponse)
                .toList();
        String nextCursor = hasNextPage
                ? encodeCatalogCursor(page.getLast())
                : null;
        return new PublicCatalogResponse(entries, nextCursor);
    }

    @Transactional(readOnly = true)
    public PublicCatalogSpeciesResponse findSpecies(
            String requestedScientificName,
            String encodedCursor
    ) {
        String normalizedScientificName = normalizeScientificName(requestedScientificName);
        ObservationCursor cursor = decodeObservationCursor(encodedCursor);
        CachedCatalogEntry summary = catalogCache.get(CATALOG_CACHE_KEY)
                .byScientificName()
                .get(normalizedScientificName);
        if (summary == null) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "모두의 도감에서 식물 종을 찾을 수 없습니다."
            );
        }
        List<PublicCatalogObservationRow> queried = repository.findSpeciesObservations(
                normalizedScientificName,
                cursor == null ? null : cursor.capturedAt(),
                cursor == null ? null : cursor.observationId(),
                DEFAULT_PAGE_SIZE + PAGE_QUERY_INCREMENT
        );
        boolean hasNextPage = queried.size() > DEFAULT_PAGE_SIZE;
        List<PublicCatalogObservationRow> page = hasNextPage
                ? queried.subList(0, DEFAULT_PAGE_SIZE)
                : queried;
        List<PublicCatalogObservationResponse> observations = page.stream()
                .map(this::toObservationResponse)
                .toList();
        String nextCursor = hasNextPage
                ? encodeObservationCursor(page.getLast())
                : null;
        return new PublicCatalogSpeciesResponse(
                summary.koreanName(),
                summary.englishName(),
                summary.speciesName(),
                summary.scientificName(),
                summary.observationCount(),
                summary.firstObservedAt(),
                summary.lastObservedAt(),
                createImageUrl(summary.representativePhotoKey()),
                summary.representativeObservationId(),
                observations,
                nextCursor
        );
    }

    private CatalogSnapshot loadCatalogSnapshot() {
        List<CachedCatalogEntry> entries = repository.findAllSpecies()
                .stream()
                .map(this::toCachedEntry)
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        Collator koreanCollator = createKoreanCollator();
        entries.sort((first, second) -> compareEntries(first, second, koreanCollator));

        Map<String, CachedCatalogEntry> byScientificName = new HashMap<>();
        for (CachedCatalogEntry entry : entries) {
            byScientificName.put(entry.normalizedScientificName(), entry);
        }
        return new CatalogSnapshot(entries, byScientificName);
    }

    private CachedCatalogEntry toCachedEntry(PublicCatalogSpeciesRow row) {
        String koreanName = trimToNull(row.koreanName());
        String englishName = trimToNull(row.englishName());
        int sortGroup = koreanName != null ? 0 : englishName != null ? 1 : 2;
        String sortName = switch (sortGroup) {
            case 0 -> koreanName;
            case 1 -> englishName;
            default -> row.scientificName();
        };
        return new CachedCatalogEntry(
                row.koreanName(),
                row.englishName(),
                row.speciesName(),
                row.scientificName(),
                normalizeSortName(row.normalizedScientificName()),
                row.observationCount(),
                row.firstObservedAt(),
                row.lastObservedAt(),
                row.representativePhotoKey(),
                row.representativeObservationId(),
                sortGroup,
                normalizeSortName(sortName),
                normalizeNullableSortName(koreanName),
                normalizeNullableSortName(englishName)
        );
    }

    private boolean matchesSearchName(CachedCatalogEntry entry, String searchName) {
        return searchName.isEmpty()
                || entry.normalizedKoreanName().contains(searchName)
                || entry.normalizedEnglishName().contains(searchName)
                || entry.normalizedScientificName().contains(searchName);
    }

    private int findStartIndex(List<CachedCatalogEntry> entries, CatalogCursor cursor) {
        if (cursor == null) {
            return 0;
        }
        Collator koreanCollator = createKoreanCollator();
        int low = 0;
        int high = entries.size();
        while (low < high) {
            int middle = (low + high) >>> 1;
            int comparison = compareEntryToCursor(entries.get(middle), cursor, koreanCollator);
            if (comparison <= 0) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }
        return low;
    }

    private int compareEntries(
            CachedCatalogEntry first,
            CachedCatalogEntry second,
            Collator koreanCollator
    ) {
        return compareSortKeys(
                first.sortGroup(),
                first.sortName(),
                first.normalizedScientificName(),
                second.sortGroup(),
                second.sortName(),
                second.normalizedScientificName(),
                koreanCollator
        );
    }

    private int compareEntryToCursor(
            CachedCatalogEntry entry,
            CatalogCursor cursor,
            Collator koreanCollator
    ) {
        return compareSortKeys(
                entry.sortGroup(),
                entry.sortName(),
                entry.normalizedScientificName(),
                cursor.sortGroup(),
                cursor.sortName(),
                cursor.normalizedScientificName(),
                koreanCollator
        );
    }

    private int compareSortKeys(
            int firstGroup,
            String firstName,
            String firstScientificName,
            int secondGroup,
            String secondName,
            String secondScientificName,
            Collator koreanCollator
    ) {
        int groupComparison = Integer.compare(firstGroup, secondGroup);
        if (groupComparison != 0) {
            return groupComparison;
        }
        int nameComparison = firstGroup == 0
                ? koreanCollator.compare(firstName, secondName)
                : firstName.compareTo(secondName);
        return nameComparison != 0
                ? nameComparison
                : firstScientificName.compareTo(secondScientificName);
    }

    private Collator createKoreanCollator() {
        Collator collator = Collator.getInstance(Locale.KOREAN);
        collator.setStrength(Collator.TERTIARY);
        return collator;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String normalizeSortName(String value) {
        return Normalizer.normalize(value.trim(), Normalizer.Form.NFC)
                .toLowerCase(Locale.ROOT);
    }

    private String normalizeNullableSortName(String value) {
        return value == null ? "" : normalizeSortName(value);
    }

    private String normalizeSearchName(String searchName) {
        if (searchName == null) {
            return "";
        }
        String normalized = normalizeSortName(searchName);
        if (normalized.length() > MAX_SEARCH_NAME_LENGTH) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "검색어는 255자 이하여야 합니다."
            );
        }
        return normalized;
    }

    private int validateLimit(int requestedLimit) {
        if (requestedLimit < 1 || requestedLimit > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "도감 페이지 크기는 1 이상 20 이하여야 합니다."
            );
        }
        return requestedLimit;
    }

    private String normalizeScientificName(String scientificName) {
        if (scientificName == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "학명이 필요합니다.");
        }
        String normalized = normalizeSortName(scientificName);
        if (normalized.isEmpty() || normalized.length() > MAX_SCIENTIFIC_NAME_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "유효한 학명이 필요합니다.");
        }
        return normalized;
    }

    private PublicCatalogEntryResponse toEntryResponse(CachedCatalogEntry entry) {
        return new PublicCatalogEntryResponse(
                entry.koreanName(),
                entry.englishName(),
                entry.speciesName(),
                entry.scientificName(),
                entry.observationCount(),
                createImageUrl(entry.representativePhotoKey()),
                entry.representativeObservationId()
        );
    }

    private PublicCatalogObservationResponse toObservationResponse(
            PublicCatalogObservationRow observation
    ) {
        return new PublicCatalogObservationResponse(
                observation.observationId(),
                observation.capturedAt(),
                createImageUrl(observation.photoKey())
        );
    }

    private String createImageUrl(String photoKey) {
        return photoKey == null
                ? null
                : imageStorage.createSavedImageReadUrl(photoKey).toString();
    }

    private CatalogCursor decodeCatalogCursor(String encodedCursor) {
        if (encodedCursor == null) {
            return null;
        }
        if (encodedCursor.isBlank() || encodedCursor.length() > MAX_CURSOR_LENGTH) {
            throw invalidCatalogCursor();
        }
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(encodedCursor);
            try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(decoded))) {
                int sortGroup = input.readInt();
                String sortName = normalizeSortName(input.readUTF());
                String normalizedScientificName = normalizeSortName(input.readUTF());
                if (input.available() != 0
                        || sortGroup < 0
                        || sortGroup > 2
                        || sortName.isBlank()
                        || sortName.length() > MAX_SORT_NAME_LENGTH
                        || normalizedScientificName.isBlank()
                        || normalizedScientificName.length() > MAX_SCIENTIFIC_NAME_LENGTH) {
                    throw invalidCatalogCursor();
                }
                return new CatalogCursor(sortGroup, sortName, normalizedScientificName);
            }
        } catch (IllegalArgumentException | IOException exception) {
            throw invalidCatalogCursor();
        }
    }

    private String encodeCatalogCursor(CachedCatalogEntry entry) {
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                output.writeInt(entry.sortGroup());
                output.writeUTF(entry.sortName());
                output.writeUTF(entry.normalizedScientificName());
            }
            return Base64.getUrlEncoder().withoutPadding().encodeToString(buffer.toByteArray());
        } catch (IOException exception) {
            throw new IllegalStateException("도감 페이지 커서를 생성하지 못했습니다.", exception);
        }
    }

    private ObservationCursor decodeObservationCursor(String encodedCursor) {
        if (encodedCursor == null) {
            return null;
        }
        if (encodedCursor.isBlank() || encodedCursor.length() > MAX_CURSOR_LENGTH) {
            throw invalidObservationCursor();
        }
        try {
            String decoded = new String(
                    Base64.getUrlDecoder().decode(encodedCursor),
                    StandardCharsets.UTF_8
            );
            String[] parts = decoded.split("\\n", -1);
            if (parts.length != 2) {
                throw invalidObservationCursor();
            }
            return new ObservationCursor(Instant.parse(parts[0]), UUID.fromString(parts[1]));
        } catch (IllegalArgumentException | DateTimeParseException exception) {
            throw invalidObservationCursor();
        }
    }

    private String encodeObservationCursor(PublicCatalogObservationRow observation) {
        String decoded = observation.capturedAt()
                + "\n"
                + observation.observationId();
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(decoded.getBytes(StandardCharsets.UTF_8));
    }

    private ResponseStatusException invalidCatalogCursor() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "유효한 도감 페이지 커서가 필요합니다.");
    }

    private ResponseStatusException invalidObservationCursor() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "유효한 관찰 페이지 커서가 필요합니다.");
    }

    private record CatalogSnapshot(
            List<CachedCatalogEntry> entries,
            Map<String, CachedCatalogEntry> byScientificName
    ) {
        private CatalogSnapshot {
            entries = List.copyOf(entries);
            byScientificName = Map.copyOf(byScientificName);
        }
    }

    private record CachedCatalogEntry(
            String koreanName,
            String englishName,
            String speciesName,
            String scientificName,
            String normalizedScientificName,
            long observationCount,
            Instant firstObservedAt,
            Instant lastObservedAt,
            String representativePhotoKey,
            UUID representativeObservationId,
            int sortGroup,
            String sortName,
            String normalizedKoreanName,
            String normalizedEnglishName
    ) {
    }

    private record CatalogCursor(
            int sortGroup,
            String sortName,
            String normalizedScientificName
    ) {
    }

    private record ObservationCursor(Instant capturedAt, UUID observationId) {
    }
}
