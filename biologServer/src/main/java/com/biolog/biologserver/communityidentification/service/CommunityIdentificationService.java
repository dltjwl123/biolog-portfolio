package com.biolog.biologserver.communityidentification.service;

import com.biolog.biologserver.challenge.domain.CommunityIdentificationCreatedActivity;
import com.biolog.biologserver.challenge.dto.ChallengeAwareResponse;
import com.biolog.biologserver.challenge.dto.ChallengeUpdates;
import com.biolog.biologserver.challenge.service.ChallengeService;
import com.biolog.biologserver.communityidentification.domain.CommunityIdentificationOpinion;
import com.biolog.biologserver.communityidentification.dto.CommunityIdentificationAggregateResponse;
import com.biolog.biologserver.communityidentification.dto.CommunityIdentificationOpinionResponse;
import com.biolog.biologserver.communityidentification.dto.CommunityIdentificationOpinionsResponse;
import com.biolog.biologserver.communityidentification.dto.SaveCommunityIdentificationOpinionRequest;
import com.biolog.biologserver.communityidentification.repository.CommunityIdentificationAggregateProjection;
import com.biolog.biologserver.communityidentification.repository.CommunityIdentificationOpinionRepository;
import com.biolog.biologserver.observation.domain.Observation;
import com.biolog.biologserver.observation.repository.ObservationRepository;
import com.biolog.biologserver.notification.service.NotificationService;
import com.biolog.biologserver.storage.service.ProfilePhotoStorage;
import com.biolog.biologserver.taxonomy.dto.TaxonResponse;
import com.biolog.biologserver.taxonomy.service.TaxonService;
import com.biolog.biologserver.user.domain.User;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeParseException;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

@Service
public class CommunityIdentificationService {
    private static final int PAGE_SIZE = 20;
    private static final int QUERY_SIZE = PAGE_SIZE + 1;
    private static final int MAX_CURSOR_LENGTH = 512;

    private final CommunityIdentificationOpinionRepository opinionRepository;
    @org.springframework.beans.factory.annotation.Autowired
    private com.biolog.biologserver.contentdeletion.ContentDeletionService contentDeletionService;
    private final ObservationRepository observationRepository;
    private final TaxonService taxonService;
    private final ProfilePhotoStorage profilePhotoStorage;
    private final ChallengeService challengeService;
    private final NotificationService notificationService;

    public CommunityIdentificationService(
            CommunityIdentificationOpinionRepository opinionRepository,
            ObservationRepository observationRepository,
            TaxonService taxonService,
            ProfilePhotoStorage profilePhotoStorage,
            ChallengeService challengeService,
            NotificationService notificationService
    ) {
        this.opinionRepository = opinionRepository;
        this.observationRepository = observationRepository;
        this.taxonService = taxonService;
        this.profilePhotoStorage = profilePhotoStorage;
        this.challengeService = challengeService;
        this.notificationService = notificationService;
    }

    @Transactional(readOnly = true)
    public CommunityIdentificationOpinionsResponse findAll(
            UUID observationId,
            Integer currentUserId,
            String encodedCursor
    ) {
        requireAccessibleObservation(requireObservation(observationId), currentUserId);
        OpinionCursor cursor = decodeCursor(encodedCursor);
        List<CommunityIdentificationOpinion> queried = opinionRepository.findPage(
                observationId,
                cursor != null,
                cursor == null ? null : cursor.createdAt(),
                cursor == null ? null : cursor.opinionId(),
                PageRequest.of(0, QUERY_SIZE)
        );
        boolean hasNextPage = queried.size() > PAGE_SIZE;
        List<CommunityIdentificationOpinion> page = hasNextPage
                ? queried.subList(0, PAGE_SIZE)
                : queried;
        List<CommunityIdentificationOpinionResponse> opinions = page.stream()
                .map(opinion -> CommunityIdentificationOpinionResponse.from(
                        opinion,
                        currentUserId,
                        profileThumbnailUrl(opinion.getUser())
                ))
                .toList();
        String nextCursor = hasNextPage ? encodeCursor(page.getLast()) : null;

        List<CommunityIdentificationAggregateProjection> aggregateProjections =
                opinionRepository.aggregateByObservationId(observationId);
        long totalCount = aggregateProjections.stream()
                .mapToLong(CommunityIdentificationAggregateProjection::getOpinionCount)
                .sum();
        long topCount = aggregateProjections.isEmpty()
                ? 0
                : aggregateProjections.getFirst().getOpinionCount();
        boolean hasUniqueTop = topCount > 0 && aggregateProjections.stream()
                .filter(projection -> projection.getOpinionCount() == topCount)
                .count() == 1;
        List<CommunityIdentificationAggregateResponse> aggregates = aggregateProjections
                .stream()
                .map(projection -> CommunityIdentificationAggregateResponse.from(
                        projection,
                        totalCount,
                        hasUniqueTop && projection.getOpinionCount() == topCount
                ))
                .toList();
        CommunityIdentificationOpinionResponse myOpinion = currentUserId == null
                ? null
                : opinionRepository.findByObservationIdAndUserId(
                        observationId,
                        currentUserId
                ).map(opinion -> CommunityIdentificationOpinionResponse.from(
                        opinion,
                        currentUserId,
                        profileThumbnailUrl(opinion.getUser())
                )).orElse(null);
        return new CommunityIdentificationOpinionsResponse(
                totalCount,
                aggregates.size(),
                aggregates,
                opinions,
                nextCursor,
                myOpinion
        );
    }

    @Transactional
    public ChallengeAwareResponse<CommunityIdentificationOpinionResponse> create(
            UUID observationId,
            User user,
            SaveCommunityIdentificationOpinionRequest request
    ) {
        Observation observation = requireActiveObservation(observationId);
        requireAccessibleObservation(observation, user.getId());
        if (opinionRepository.existsByObservationIdAndUserId(
                observationId,
                user.getId()
        )) {
            throw duplicateOpinion();
        }
        if (opinionRepository.findFirstByObservationIdAndUserId(observationId, user.getId()).isPresent()) {
            throw duplicateOpinion();
        }
        TaxonResponse taxon = taxonService.requireActiveSpecies(request.taxonId());
        CommunityIdentificationOpinion opinion = CommunityIdentificationOpinion.create(
                observation, user, taxon, request.description());
        try {
            CommunityIdentificationOpinion saved = opinionRepository.saveAndFlush(opinion);
            ChallengeUpdates challengeUpdates = challengeService.process(
                    new CommunityIdentificationCreatedActivity(
                            saved.getId(),
                            user.getId(),
                            observationId,
                            observation.getUser().getId(),
                            saved.getCreatedAt()
                    )
            );
            notificationService.createIdentificationOpinionNotification(saved);
            return ChallengeAwareResponse.of(
                    CommunityIdentificationOpinionResponse.from(
                            saved,
                            user.getId(),
                            profileThumbnailUrl(saved.getUser())
                    ),
                    challengeUpdates
            );
        } catch (DataIntegrityViolationException exception) {
            throw duplicateOpinion();
        }
    }

    @Transactional
    public CommunityIdentificationOpinionResponse update(
            UUID observationId,
            UUID opinionId,
            User user,
            SaveCommunityIdentificationOpinionRequest request
    ) {
        CommunityIdentificationOpinion opinion = requireOpinion(observationId, opinionId);
        requireOwner(opinion, user);
        requireActiveObservation(opinion.getObservation());
        requireAccessibleObservation(opinion.getObservation(), user.getId());
        TaxonResponse taxon = taxonService.requireActiveSpecies(request.taxonId());
        opinion.update(taxon, request.description());
        CommunityIdentificationOpinion saved = opinionRepository.saveAndFlush(opinion);
        return CommunityIdentificationOpinionResponse.from(
                saved,
                user.getId(),
                profileThumbnailUrl(saved.getUser())
        );
    }

    @Transactional
    public void delete(UUID observationId, UUID opinionId, User user) {
        CommunityIdentificationOpinion opinion = requireOpinion(observationId, opinionId);
        requireOwner(opinion, user);
        requireActiveObservation(opinion.getObservation());
        contentDeletionService.deleteOpinion(opinionId);
    }

    private Observation requireObservation(UUID observationId) {
        return observationRepository.findById(observationId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "관찰 기록을 찾을 수 없습니다."
                ));
    }

    private Observation requireActiveObservation(UUID observationId) {
        Observation observation = requireObservation(observationId);
        requireActiveObservation(observation);
        return observation;
    }

    private void requireActiveObservation(Observation observation) {
        if (observation.isDeleted() || observation.isModerationHidden()) {
            throw new ResponseStatusException(
                    HttpStatus.GONE,
                    "삭제된 관찰내역입니다."
            );
        }
    }

    private void requireAccessibleObservation(Observation observation, Integer currentUserId) {
        if (observation.isInvisible()
                && !observation.getUser().getId().equals(currentUserId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "비공개 전환된 관찰내역입니다."
            );
        }
    }

    private CommunityIdentificationOpinion requireOpinion(
            UUID observationId,
            UUID opinionId
    ) {
        return opinionRepository.findByIdAndObservationId(opinionId, observationId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "동정 의견을 찾을 수 없습니다."
                ));
    }

    private void requireOwner(CommunityIdentificationOpinion opinion, User user) {
        if (!opinion.getUser().getId().equals(user.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "자신의 동정 의견만 변경할 수 있습니다."
            );
        }
    }

    private String profileThumbnailUrl(User user) {
        return user.getPublicProfilePhotoPath() == null
                ? null
                : profilePhotoStorage.createThumbnailReadUrl(
                        user.getPublicProfilePhotoPath()
                ).toString();
    }

    private String encodeCursor(CommunityIdentificationOpinion opinion) {
        String value = opinion.getCreatedAt() + "\n" + opinion.getId();
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private OpinionCursor decodeCursor(String encodedCursor) {
        if (encodedCursor == null) {
            return null;
        }
        if (encodedCursor.isBlank() || encodedCursor.length() > MAX_CURSOR_LENGTH) {
            throw invalidCursor();
        }
        try {
            String decoded = new String(
                    Base64.getUrlDecoder().decode(encodedCursor),
                    StandardCharsets.UTF_8
            );
            String[] parts = decoded.split("\\n", -1);
            if (parts.length != 2) {
                throw invalidCursor();
            }
            return new OpinionCursor(Instant.parse(parts[0]), UUID.fromString(parts[1]));
        } catch (IllegalArgumentException | DateTimeParseException exception) {
            throw invalidCursor();
        }
    }

    private static ResponseStatusException duplicateOpinion() {
        return new ResponseStatusException(
                HttpStatus.CONFLICT,
                "이미 이 관찰에 동정 의견을 남겼습니다."
        );
    }

    private static ResponseStatusException invalidCursor() {
        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "유효한 동정 의견 페이지 커서가 필요합니다."
        );
    }

    private record OpinionCursor(Instant createdAt, UUID opinionId) {
    }
}
