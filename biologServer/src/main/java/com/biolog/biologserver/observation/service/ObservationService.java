package com.biolog.biologserver.observation.service;

import com.biolog.biologserver.catalog.service.PublicCatalogService;
import com.biolog.biologserver.challenge.domain.ObservationCreatedActivity;
import com.biolog.biologserver.challenge.dto.ChallengeAwareResponse;
import com.biolog.biologserver.challenge.dto.ChallengeUpdates;
import com.biolog.biologserver.challenge.service.ChallengeService;
import com.biolog.biologserver.identification.dto.PendingIdentification;
import com.biolog.biologserver.identification.service.IdentificationSaveTokenService;
import com.biolog.biologserver.observation.domain.Observation;
import com.biolog.biologserver.observation.domain.ObservationMapMode;
import com.biolog.biologserver.observation.domain.ObservationVisibility;
import com.biolog.biologserver.observation.domain.ObscuredLocationGenerator;
import com.biolog.biologserver.observation.dto.CreateObservationRequest;
import com.biolog.biologserver.observation.dto.ObservationAiCandidateResponse;
import com.biolog.biologserver.observation.dto.ObservationAiIdentificationResponse;
import com.biolog.biologserver.observation.dto.ObservationCollectionEntryResponse;
import com.biolog.biologserver.observation.dto.ObservationCollectionPreview;
import com.biolog.biologserver.observation.dto.ObservationCollectionResponse;
import com.biolog.biologserver.observation.dto.ObservationCollectionSpeciesObservationResponse;
import com.biolog.biologserver.observation.dto.ObservationCollectionSpeciesResponse;
import com.biolog.biologserver.observation.dto.ObservationDetailPhotoResponse;
import com.biolog.biologserver.observation.dto.ObservationDetailResponse;
import com.biolog.biologserver.observation.dto.ObservationMapMarkerResponse;
import com.biolog.biologserver.observation.dto.ObservationMapResponse;
import com.biolog.biologserver.observation.dto.ObservationResponse;
import com.biolog.biologserver.observation.dto.RecentObservationResponse;
import com.biolog.biologserver.observation.dto.RecentObservationsResponse;
import com.biolog.biologserver.observation.dto.UpdateObservationRequest;
import com.biolog.biologserver.observation.repository.ObservationCollectionEntryProjection;
import com.biolog.biologserver.observation.repository.ObservationCollectionObservationProjection;
import com.biolog.biologserver.observation.repository.ObservationCollectionTotalsProjection;
import com.biolog.biologserver.observation.repository.ObservationRepository;
import com.biolog.biologserver.observation.repository.RecentObservationProjection;
import com.biolog.biologserver.storage.service.ObservationImageStorage;
import com.biolog.biologserver.storage.service.ProfilePhotoStorage;
import com.biolog.biologserver.taxonomy.domain.SpeciesNames;
import com.biolog.biologserver.user.domain.User;

import org.springframework.data.domain.PageRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeParseException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class ObservationService {
    private static final int CLUSTER_MAX_ZOOM = 18;
    private static final double CLUSTER_CELL_SIZE = 64.0;
    private static final double MAX_MAP_REQUEST_WORLD_PIXELS = 4_096.0;
    private static final int MAX_QUERY_LENGTH = 50;
    private static final int MAX_SCIENTIFIC_NAME_LENGTH = 255;
    private static final int COLLECTION_PAGE_SIZE = 20;
    private static final int COLLECTION_PAGE_QUERY_SIZE = COLLECTION_PAGE_SIZE + 1;
    private static final int COLLECTION_PREVIEW_SIZE = 3;
    private static final int MAX_CURSOR_LENGTH = 512;
    private static final int MAX_RECENT_OBSERVATION_LIMIT = 20;

    private final ObservationRepository observationRepository;
    @Autowired
    private com.biolog.biologserver.contentdeletion.ContentDeletionService contentDeletionService;
    private final IdentificationSaveTokenService tokenService;
    private final ObservationImageStorage imageStorage;
    private final ProfilePhotoStorage profilePhotoStorage;
    private final TransactionTemplate transactionTemplate;
    private final ChallengeService challengeService;
    private final PublicCatalogService publicCatalogService;
    private final ObscuredLocationGenerator obscuredLocationGenerator;

    public ObservationService(
            ObservationRepository observationRepository,
            IdentificationSaveTokenService tokenService,
            ObservationImageStorage imageStorage,
            ProfilePhotoStorage profilePhotoStorage,
            TransactionTemplate transactionTemplate,
            ChallengeService challengeService,
            PublicCatalogService publicCatalogService
    ) {
        this(
                observationRepository,
                tokenService,
                imageStorage,
                profilePhotoStorage,
                transactionTemplate,
                challengeService,
                new ObscuredLocationGenerator(),
                publicCatalogService
        );
    }

    @Autowired
    public ObservationService(
            ObservationRepository observationRepository,
            IdentificationSaveTokenService tokenService,
            ObservationImageStorage imageStorage,
            ProfilePhotoStorage profilePhotoStorage,
            TransactionTemplate transactionTemplate,
            ChallengeService challengeService,
            ObscuredLocationGenerator obscuredLocationGenerator,
            PublicCatalogService publicCatalogService
    ) {
        this.observationRepository = observationRepository;
        this.tokenService = tokenService;
        this.imageStorage = imageStorage;
        this.profilePhotoStorage = profilePhotoStorage;
        this.transactionTemplate = transactionTemplate;
        this.challengeService = challengeService;
        this.publicCatalogService = publicCatalogService;
        this.obscuredLocationGenerator = obscuredLocationGenerator;
    }

    public ChallengeAwareResponse<ObservationResponse> save(
            User user,
            String idempotencyKey,
            CreateObservationRequest request
    ) {
        validateIdempotencyKey(idempotencyKey);
        Observation existing = observationRepository
                .findByUserIdAndIdempotencyKey(user.getId(), idempotencyKey)
                .orElse(null);
        if (existing != null) {
            requireNotDeleted(existing);
            return ChallengeAwareResponse.of(
                    ObservationResponse.from(existing),
                    ChallengeUpdates.empty()
            );
        }

        PendingIdentification pending = tokenService.verify(request.saveToken(), user.getId());
        validateIdentificationId(idempotencyKey, pending);
        if (request.selectedCandidateIndex() >= pending.candidates().size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "선택한 동정 후보가 유효하지 않습니다.");
        }
        PendingIdentification observationData = resolveObservationLocation(pending, request);
        ObservationVisibility visibility = request.resolvedVisibility();
        ObscuredLocationGenerator.Location obscuredLocation = visibility == ObservationVisibility.OBSCURED
                ? obscuredLocationGenerator.generate(
                        observationData.latitude(), observationData.longitude()
                )
                : null;

        UUID observationId = UUID.randomUUID();
        List<String> permanentKeys = new ArrayList<>();
        try {
            for (PendingIdentification.Photo photo : pending.photos()) {
                permanentKeys.add(imageStorage.copyToObservation(
                        photo.pendingKey(), user.getId(), observationId
                ));
            }
            SavedObservation saved = transactionTemplate.execute(status -> {
                Observation created = observationRepository.saveAndFlush(Observation.create(
                            observationId,
                            user,
                            idempotencyKey,
                            observationData,
                            request.selectedCandidateIndex(),
                            permanentKeys,
                            visibility,
                            obscuredLocation
                    ));
                ChallengeUpdates challengeUpdates = challengeService.process(
                        new ObservationCreatedActivity(
                                created.getId(),
                                user.getId(),
                                created.getSelectedScientificNameWithoutAuthor(),
                                created.getCreatedAt()
                        )
                );
                publicCatalogService.invalidateCacheAfterCommit();
                return new SavedObservation(created, challengeUpdates);
            });
            if (saved == null) {
                throw new IllegalStateException("관찰 기록 저장 결과가 없습니다.");
            }
            pending.photos().forEach(photo -> imageStorage.deleteQuietly(photo.pendingKey()));
            return ChallengeAwareResponse.of(
                    ObservationResponse.from(saved.observation()),
                    saved.challengeUpdates()
            );
        } catch (RuntimeException exception) {
            permanentKeys.forEach(imageStorage::deleteQuietly);
            Observation concurrentlySaved = observationRepository
                    .findByUserIdAndIdempotencyKey(user.getId(), idempotencyKey)
                    .orElse(null);
            if (concurrentlySaved != null) {
                requireNotDeleted(concurrentlySaved);
                return ChallengeAwareResponse.of(
                        ObservationResponse.from(concurrentlySaved),
                        ChallengeUpdates.empty()
                );
            }
            throw exception;
        }
    }

    private PendingIdentification resolveObservationLocation(
            PendingIdentification pending,
            CreateObservationRequest request
    ) {
        if (!pending.requiresUserSelectedLocation()) {
            return pending;
        }
        if (request.latitude() == null || request.longitude() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "앨범 관찰의 위치를 선택해 주세요.");
        }
        double latitude = request.latitude();
        double longitude = request.longitude();
        if (!Double.isFinite(latitude) || !Double.isFinite(longitude)
                || latitude < -90.0 || latitude > 90.0
                || longitude < -180.0 || longitude > 180.0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "유효하지 않은 관찰 위치입니다.");
        }
        return pending.withCustomLocation(latitude, longitude);
    }

    private record SavedObservation(
            Observation observation,
            ChallengeUpdates challengeUpdates
    ) {
    }

    @Transactional
    public void update(User user, UUID observationId, UpdateObservationRequest request) {
        Observation observation = observationRepository.findById(observationId)
                .orElseThrow(() -> observationNotFound());
        requireOwner(observation, user);
        requireNotDeleted(observation);
        if (observation.isModerationHidden()) {
            throw deletedObservation();
        }
        if (request.visibility() == null || request.visibility().isBlank()) {
            observation.updateVisibility(Boolean.TRUE.equals(request.isInvisible()));
            publicCatalogService.invalidateCacheAfterCommit();
            return;
        }
        ObservationVisibility visibility = request.resolvedVisibility();
        ObscuredLocationGenerator.Location obscuredLocation =
                visibility == ObservationVisibility.OBSCURED
                        && observation.getObscuredLatitude() == null
                ? obscuredLocationGenerator.generate(
                        observation.getLatitude(), observation.getLongitude()
                )
                : null;
        observation.updateVisibility(visibility, obscuredLocation);
        publicCatalogService.invalidateCacheAfterCommit();
    }

    @Transactional
    public void delete(User user, UUID observationId) {
        Observation observation = observationRepository.findById(observationId)
                .orElseThrow(() -> observationNotFound());
        requireOwner(observation, user);
        contentDeletionService.deleteObservation(observationId, user.getId());
        publicCatalogService.invalidateCacheAfterCommit();
    }

    @Transactional(readOnly = true)
    public RecentObservationsResponse findRecent(int requestedLimit) {
        if (requestedLimit < 1 || requestedLimit > MAX_RECENT_OBSERVATION_LIMIT) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "최근 관찰 조회 개수는 1 이상 20 이하여야 합니다."
            );
        }
        List<RecentObservationResponse> observations = observationRepository
                .findRecentPublicObservations(PageRequest.of(0, requestedLimit))
                .stream()
                .map(this::toRecentObservationResponse)
                .toList();
        return new RecentObservationsResponse(observations);
    }

    private RecentObservationResponse toRecentObservationResponse(
            RecentObservationProjection observation
    ) {
        String speciesName = SpeciesNames.of(
                observation.getKoreanName(),
                observation.getEnglishName(),
                observation.getScientificName()
        ).speciesName();
        return new RecentObservationResponse(
                normalizeCollectionObservationId(observation.getObservationId()),
                observation.getKoreanName(),
                observation.getEnglishName(),
                speciesName,
                observation.getScientificName(),
                normalizeCollectionTimestamp(observation.getCapturedAt()),
                observation.getObserverId(),
                observation.getObserverNickname(),
                createSavedImageReadUrl(observation.getPhotoKey())
        );
    }

    @Transactional(readOnly = true)
    public ObservationCollectionResponse findCollection(
            Integer userId,
            Integer viewerUserId,
            String encodedCursor
    ) {
        CollectionEntriesCursor cursor = decodeCollectionEntriesCursor(encodedCursor);
        ObservationCollectionTotalsProjection totals = observationRepository
                .findCollectionTotals(userId, viewerUserId);
        List<ObservationCollectionEntryProjection> queried = observationRepository
                .findCollectionEntries(
                        userId,
                        viewerUserId,
                        cursor != null,
                        cursor == null ? null : cursor.lastObservedAt(),
                        cursor == null ? null : cursor.scientificName(),
                        PageRequest.of(0, COLLECTION_PAGE_QUERY_SIZE)
                );
        boolean hasNextPage = queried.size() > COLLECTION_PAGE_SIZE;
        List<ObservationCollectionEntryProjection> page = hasNextPage
                ? queried.subList(0, COLLECTION_PAGE_SIZE)
                : queried;
        List<ObservationCollectionEntryResponse> entries = page.stream()
                .map(this::toCollectionEntryResponse)
                .toList();
        String nextCursor = hasNextPage
                ? encodeCollectionEntriesCursor(page.getLast())
                : null;
        return new ObservationCollectionResponse(
                Math.toIntExact(totals.getSpeciesCount()),
                totals.getObservationCount(),
                entries,
                nextCursor
        );
    }

    @Transactional(readOnly = true)
    public ObservationCollectionPreview findCollectionPreview(
            Integer userId,
            Integer viewerUserId
    ) {
        ObservationCollectionTotalsProjection totals = observationRepository
                .findCollectionTotals(userId, viewerUserId);
        List<ObservationCollectionEntryResponse> entries = observationRepository
                .findCollectionEntries(
                        userId,
                        viewerUserId,
                        false,
                        null,
                        null,
                        PageRequest.of(0, COLLECTION_PREVIEW_SIZE)
                )
                .stream()
                .map(this::toCollectionEntryResponse)
                .toList();
        return new ObservationCollectionPreview(
                Math.toIntExact(totals.getSpeciesCount()),
                totals.getObservationCount(),
                totals.getInvisibleObservationCount(),
                entries
        );
    }

    private ObservationCollectionEntryResponse toCollectionEntryResponse(
            ObservationCollectionEntryProjection entry
    ) {
        return new ObservationCollectionEntryResponse(
                entry.getKoreanName(),
                entry.getEnglishName(),
                entry.getSpeciesName(),
                entry.getScientificName(),
                entry.getObservationCount(),
                entry.getInvisibleObservationCount(),
                normalizeCollectionTimestamp(entry.getFirstObservedAt()),
                normalizeCollectionTimestamp(entry.getLastObservedAt()),
                createSavedImageReadUrl(entry.getRepresentativePhotoKey())
        );
    }

    @Transactional(readOnly = true)
    public ObservationCollectionSpeciesResponse findCollectionSpecies(
            Integer userId,
            Integer viewerUserId,
            String requestedScientificName,
            String encodedCursor
    ) {
        String scientificName = normalizeScientificName(requestedScientificName);
        CollectionCursor cursor = decodeCollectionCursor(encodedCursor);
        ObservationCollectionEntryProjection summary = observationRepository
                .findCollectionSpeciesEntry(userId, viewerUserId, scientificName)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "도감에서 식물 종을 찾을 수 없습니다."
                ));
        List<ObservationCollectionObservationProjection> queried = observationRepository
                .findCollectionSpeciesObservations(
                        userId,
                        viewerUserId,
                        scientificName,
                        cursor != null,
                        cursor == null ? null : cursor.capturedAt(),
                        cursor == null ? null : cursor.observationId().toString(),
                        COLLECTION_PAGE_QUERY_SIZE
                );
        boolean hasNextPage = queried.size() > COLLECTION_PAGE_SIZE;
        List<ObservationCollectionObservationProjection> page = hasNextPage
                ? queried.subList(0, COLLECTION_PAGE_SIZE)
                : queried;
        List<ObservationCollectionSpeciesObservationResponse> observations = page.stream()
                .map(observation -> new ObservationCollectionSpeciesObservationResponse(
                        normalizeCollectionObservationId(observation.getObservationId()),
                        normalizeCollectionTimestamp(observation.getCapturedAt()),
                        createSavedImageReadUrl(observation.getPhotoKey()),
                        observation.getIsInvisible()
                ))
                .toList();
        String nextCursor = hasNextPage
                ? encodeCollectionCursor(page.getLast())
                : null;
        return new ObservationCollectionSpeciesResponse(
                summary.getKoreanName(),
                summary.getEnglishName(),
                summary.getSpeciesName(),
                summary.getScientificName(),
                summary.getObservationCount(),
                normalizeCollectionTimestamp(summary.getFirstObservedAt()),
                normalizeCollectionTimestamp(summary.getLastObservedAt()),
                createSavedImageReadUrl(summary.getRepresentativePhotoKey()),
                observations,
                nextCursor
        );
    }

    private String normalizeScientificName(String scientificName) {
        if (scientificName == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "학명이 필요합니다.");
        }
        String normalized = scientificName.trim();
        if (normalized.isEmpty() || normalized.length() > MAX_SCIENTIFIC_NAME_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "유효한 학명이 필요합니다.");
        }
        return normalized;
    }

    private CollectionCursor decodeCollectionCursor(String encodedCursor) {
        if (encodedCursor == null) {
            return null;
        }
        if (encodedCursor.isBlank() || encodedCursor.length() > MAX_CURSOR_LENGTH) {
            throw invalidCollectionCursor();
        }
        try {
            String decoded = new String(
                    Base64.getUrlDecoder().decode(encodedCursor),
                    StandardCharsets.UTF_8
            );
            String[] parts = decoded.split("\\n", -1);
            if (parts.length != 2) {
                throw invalidCollectionCursor();
            }
            return new CollectionCursor(
                    Instant.parse(parts[0]),
                    UUID.fromString(parts[1])
            );
        } catch (IllegalArgumentException | DateTimeParseException exception) {
            throw invalidCollectionCursor();
        }
    }

    private CollectionEntriesCursor decodeCollectionEntriesCursor(String encodedCursor) {
        if (encodedCursor == null) {
            return null;
        }
        if (encodedCursor.isBlank() || encodedCursor.length() > MAX_CURSOR_LENGTH) {
            throw invalidCollectionCursor();
        }
        try {
            String decoded = new String(
                    Base64.getUrlDecoder().decode(encodedCursor),
                    StandardCharsets.UTF_8
            );
            String[] parts = decoded.split("\\n", -1);
            if (parts.length != 2
                    || parts[1].isBlank()
                    || parts[1].length() > MAX_SCIENTIFIC_NAME_LENGTH) {
                throw invalidCollectionCursor();
            }
            return new CollectionEntriesCursor(Instant.parse(parts[0]), parts[1]);
        } catch (IllegalArgumentException | DateTimeParseException exception) {
            throw invalidCollectionCursor();
        }
    }

    private String encodeCollectionEntriesCursor(
            ObservationCollectionEntryProjection entry
    ) {
        String decoded = normalizeCollectionTimestamp(entry.getLastObservedAt())
                + "\n"
                + entry.getScientificName();
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(decoded.getBytes(StandardCharsets.UTF_8));
    }

    private String encodeCollectionCursor(
            ObservationCollectionObservationProjection observation
    ) {
        String decoded = normalizeCollectionTimestamp(observation.getCapturedAt())
                + "\n"
                + normalizeCollectionObservationId(observation.getObservationId());
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(decoded.getBytes(StandardCharsets.UTF_8));
    }

    private ResponseStatusException invalidCollectionCursor() {
        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "유효한 도감 페이지 커서가 필요합니다."
        );
    }

    private String createSavedImageReadUrl(String photoKey) {
        return photoKey == null
                ? null
                : imageStorage.createSavedImageReadUrl(photoKey).toString();
    }

    private Instant normalizeCollectionTimestamp(Object value) {
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof OffsetDateTime offsetDateTime) {
            return offsetDateTime.toInstant();
        }
        throw new IllegalStateException(
                "지원하지 않는 관찰 도감 시간 타입입니다: "
                        + (value == null ? "null" : value.getClass().getName())
        );
    }

    private UUID normalizeCollectionObservationId(Object value) {
        if (value instanceof UUID uuid) {
            return uuid;
        }
        if (value instanceof String string) {
            try {
                return UUID.fromString(string);
            } catch (IllegalArgumentException exception) {
                throw unsupportedCollectionObservationId(value);
            }
        }
        if (value instanceof byte[] bytes && bytes.length == 16) {
            ByteBuffer buffer = ByteBuffer.wrap(bytes);
            return new UUID(buffer.getLong(), buffer.getLong());
        }
        throw unsupportedCollectionObservationId(value);
    }

    private IllegalStateException unsupportedCollectionObservationId(Object value) {
        return new IllegalStateException(
                "지원하지 않는 관찰 도감 ID 타입입니다: "
                        + (value == null ? "null" : value.getClass().getName())
        );
    }

    private record CollectionCursor(Instant capturedAt, UUID observationId) {
    }

    private record CollectionEntriesCursor(Instant lastObservedAt, String scientificName) {
    }

    @Transactional(readOnly = true)
    public ObservationMapResponse findForMap(
            Integer currentUserId,
            double south,
            double west,
            double north,
            double east,
            double zoom,
            String requestedMode,
            String query
    ) {
        validateMapRequest(south, west, north, east, zoom);
        ObservationMapMode mode = ObservationMapMode.from(requestedMode);
        validateMapMode(mode, zoom);
        String queryPattern = normalizeQueryPattern(query);
        List<ObservationMapMarkerResponse> markers = switch (mode) {
            case OBSERVATIONS -> findMapObservations(
                    currentUserId, south, west, north, east, queryPattern
            );
            case CLUSTERS -> findMapClusters(
                    currentUserId, south, west, north, east, zoom, queryPattern
            );
        };
        return new ObservationMapResponse(markers);
    }

    @Transactional(readOnly = true)
    public ObservationDetailResponse findDetail(Integer currentUserId, UUID observationId) {
        Observation observation = observationRepository.findDetailById(observationId)
                .orElseThrow(() -> observationNotFound());
        requireNotDeleted(observation);
        if (observation.isModerationHidden()) {
            throw deletedObservation();
        }
        if (observation.isInvisible()
                && !observation.getUser().getId().equals(currentUserId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "비공개 전환된 관찰내역입니다."
            );
        }
        List<ObservationDetailPhotoResponse> photos = observation.getPhotos().stream()
                .map(photo -> new ObservationDetailPhotoResponse(
                        photo.getImageIndex(),
                        imageStorage.createSavedImageReadUrl(photo.getS3ObjectKey()).toString(),
                        photo.getOrgan()
                ))
                .toList();
        List<ObservationAiCandidateResponse> candidates = observationRepository
                .findCandidatesByObservationIdOrderByCandidateIndex(observationId)
                .stream()
                .map(ObservationAiCandidateResponse::from)
                .toList();
        ObservationAiIdentificationResponse aiIdentification = candidates.isEmpty()
                ? null
                : createAiIdentification(observation, candidates);
        return ObservationDetailResponse.from(
                observation,
                currentUserId,
                profileThumbnailUrl(observation.getUser()),
                photos,
                aiIdentification
        );
    }

    private String profileThumbnailUrl(User user) {
        return user.getPublicProfilePhotoPath() == null
                ? null
                : profilePhotoStorage.createThumbnailReadUrl(
                        user.getPublicProfilePhotoPath()
                ).toString();
    }

    private ObservationAiIdentificationResponse createAiIdentification(
            Observation observation,
            List<ObservationAiCandidateResponse> candidates
    ) {
        return new ObservationAiIdentificationResponse(
                observation.getIdentificationProvider().getApiValue(),
                observation.getIdentificationModelVersion(),
                observation.getSelectedCandidateIndex(),
                candidates
        );
    }

    private List<ObservationMapMarkerResponse> findMapObservations(
            Integer currentUserId,
            double south,
            double west,
            double north,
            double east,
            String queryPattern
    ) {
        return observationRepository.findMapPoints(
                        currentUserId, south, west, north, east, queryPattern
                )
                .stream()
                .map(point -> ObservationMapMarkerResponse.observation(
                        point.observationId(),
                        point.koreanName(),
                        point.englishName(),
                        point.scientificName(),
                        point.latitude(),
                        point.longitude(),
                        point.capturedAt(),
                        point.ownerId().equals(currentUserId),
                        point.isUserSelectedLocation(),
                        point.isObscured()
                ))
                .toList();
    }

    private List<ObservationMapMarkerResponse> findMapClusters(
            Integer currentUserId,
            double south,
            double west,
            double north,
            double east,
            double zoom,
            String queryPattern
    ) {
        double worldSize = 256.0 * Math.pow(2.0, zoom);
        return observationRepository.findMapClusters(
                        currentUserId,
                        south,
                        west,
                        north,
                        east,
                        worldSize,
                        CLUSTER_CELL_SIZE,
                        queryPattern
                ).stream()
                .map(cluster -> cluster.getObservationCount() > 1
                        ? ObservationMapMarkerResponse.cluster(
                                cluster.getLatitude(),
                                cluster.getLongitude(),
                                cluster.getObservationCount()
                        )
                        : ObservationMapMarkerResponse.observation(
                                UUID.fromString(cluster.getObservationId()),
                                cluster.getKoreanName(),
                                cluster.getEnglishName(),
                                cluster.getScientificName(),
                                cluster.getLatitude(),
                                cluster.getLongitude(),
                                cluster.getCapturedAt(),
                                cluster.getOwnerId().equals(currentUserId),
                                Integer.valueOf(1).equals(cluster.getUserSelectedLocation()),
                                Integer.valueOf(1).equals(cluster.getObscured())
                        ))
                .toList();
    }

    private void validateMapRequest(
            double south,
            double west,
            double north,
            double east,
            double zoom
    ) {
        boolean coordinatesAreFinite = Double.isFinite(south)
                && Double.isFinite(west)
                && Double.isFinite(north)
                && Double.isFinite(east);
        if (!coordinatesAreFinite
                || south < -85.05112878
                || north > 85.05112878
                || west < -180.0
                || east > 180.0
                || south >= north
                || west >= east
                || zoom < 0
                || zoom > 21) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "유효한 지도 영역이 필요합니다.");
        }

        double worldSize = 256.0 * Math.pow(2.0, zoom);
        double width = (east - west) / 360.0 * worldSize;
        double height = worldPixelY(south, worldSize) - worldPixelY(north, worldSize);
        if (width > MAX_MAP_REQUEST_WORLD_PIXELS || height > MAX_MAP_REQUEST_WORLD_PIXELS) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "현재 확대 수준에 비해 조회 범위가 너무 넓습니다. 지도를 확대해 주세요."
            );
        }
    }

    private void validateMapMode(ObservationMapMode mode, double zoom) {
        boolean clusterModeExpected = zoom <= CLUSTER_MAX_ZOOM;
        if ((mode == ObservationMapMode.CLUSTERS) != clusterModeExpected) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "줌 레벨과 지도 조회 모드가 일치하지 않습니다.");
        }
    }

    private String normalizeQueryPattern(String query) {
        if (query == null || query.isBlank()) {
            return null;
        }
        String normalized = query.trim().toLowerCase(Locale.ROOT);
        if (normalized.length() > MAX_QUERY_LENGTH) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "검색어는 50자 이하로 입력해 주세요."
            );
        }
        String escaped = normalized
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
        return "%" + escaped + "%";
    }

    private double worldPixelY(double latitude, double worldSize) {
        double radians = Math.toRadians(latitude);
        double mercator = Math.log(Math.tan(radians) + 1.0 / Math.cos(radians));
        return (1.0 - mercator / Math.PI) / 2.0 * worldSize;
    }

    private void validateIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null || !idempotencyKey.matches("[A-Za-z0-9_-]{16,64}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "유효한 Idempotency-Key가 필요합니다.");
        }
    }

    private void validateIdentificationId(String idempotencyKey, PendingIdentification pending) {
        if (!pending.identificationId().toString().equals(idempotencyKey)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Idempotency-Key가 동정 결과와 일치하지 않습니다."
            );
        }
    }

    private ResponseStatusException observationNotFound() {
        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "관찰 기록을 찾을 수 없습니다."
        );
    }

    private void requireOwner(Observation observation, User user) {
        if (!observation.getUser().getId().equals(user.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "자신의 관찰 기록만 변경할 수 있습니다."
            );
        }
    }

    private void requireNotDeleted(Observation observation) {
        if (observation.isDeleted()) {
            throw deletedObservation();
        }
    }

    private ResponseStatusException deletedObservation() {
        return new ResponseStatusException(
                HttpStatus.GONE,
                "삭제된 관찰내역입니다."
        );
    }
}
