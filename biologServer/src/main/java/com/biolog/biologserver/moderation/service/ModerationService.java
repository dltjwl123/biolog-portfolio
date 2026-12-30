package com.biolog.biologserver.moderation.service;

import com.biolog.biologserver.catalog.service.PublicCatalogService;
import com.biolog.biologserver.communityidentification.domain.CommunityIdentificationOpinion;
import com.biolog.biologserver.communityidentification.repository.CommunityIdentificationOpinionRepository;
import com.biolog.biologserver.moderation.domain.ModerationAction;
import com.biolog.biologserver.moderation.domain.ModerationCase;
import com.biolog.biologserver.moderation.domain.ModerationStatus;
import com.biolog.biologserver.moderation.domain.ModerationTargetType;
import com.biolog.biologserver.moderation.dto.ModerationCaseDetailResponse;
import com.biolog.biologserver.moderation.dto.ModerationCaseSummaryResponse;
import com.biolog.biologserver.moderation.repository.ModerationActionRepository;
import com.biolog.biologserver.moderation.repository.ModerationCaseRepository;
import com.biolog.biologserver.observation.domain.Observation;
import com.biolog.biologserver.observation.repository.ObservationRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
public class ModerationService {
    private final ModerationCaseRepository caseRepository;
    private final ModerationActionRepository actionRepository;
    private final ObservationRepository observationRepository;
    private final CommunityIdentificationOpinionRepository opinionRepository;
    private final PublicCatalogService publicCatalogService;
    private final ModerationCaseResponseFactory responseFactory;

    public ModerationService(
            ModerationCaseRepository caseRepository,
            ModerationActionRepository actionRepository,
            ObservationRepository observationRepository,
            CommunityIdentificationOpinionRepository opinionRepository,
            PublicCatalogService publicCatalogService,
            ModerationCaseResponseFactory responseFactory
    ) {
        this.caseRepository = caseRepository;
        this.actionRepository = actionRepository;
        this.observationRepository = observationRepository;
        this.opinionRepository = opinionRepository;
        this.publicCatalogService = publicCatalogService;
        this.responseFactory = responseFactory;
    }

    @Transactional(readOnly = true)
    public List<ModerationCaseSummaryResponse> findAll(ModerationStatus status, int page, int size) {
        if (page < 0 || page > 1000000 || size < 1 || size > 100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "페이지 범위가 올바르지 않습니다.");
        return caseRepository.findAllByStatusAndTargetTypeInOrderByLastReportedAtDesc(status, List.of(ModerationTargetType.OBSERVATION, ModerationTargetType.IDENTIFICATION_OPINION),
                org.springframework.data.domain.PageRequest.of(page, size)).stream().map(ModerationCaseSummaryResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ModerationCaseDetailResponse find(UUID caseId) {
        ModerationCase moderationCase = requireCase(caseId);
        requireContentCase(moderationCase);
        return responseFactory.create(moderationCase);
    }

    @Transactional
    public ModerationCaseDetailResponse dismiss(
            UUID caseId,
            UUID adminId,
            String requestId,
            String note
    ) {
        ModerationCase moderationCase = requireCase(caseId);
        requireContentCase(moderationCase);
        if (moderationCase.getStatus() != ModerationStatus.DISMISSED) {
            requireStatus(moderationCase, ModerationStatus.OPEN);
        }
        return transition(moderationCase, ModerationStatus.DISMISSED, adminId, requestId, note);
    }

    @Transactional
    public ModerationCaseDetailResponse hide(UUID caseId, UUID adminId, String requestId, String note) {
        ModerationCase moderationCase = requireCase(caseId);
        requireContentCase(moderationCase);
        if (moderationCase.getStatus() != ModerationStatus.HIDDEN) {
            requireStatus(moderationCase, ModerationStatus.OPEN);
            hideTarget(moderationCase);
            invalidateCatalogIfObservation(moderationCase);
        }
        return transition(moderationCase, ModerationStatus.HIDDEN, adminId, requestId, note);
    }

    @Transactional
    public ModerationCaseDetailResponse restore(UUID caseId, UUID adminId, String requestId, String note) {
        ModerationCase moderationCase = requireCase(caseId);
        requireContentCase(moderationCase);
        if (moderationCase.getStatus() != ModerationStatus.OPEN) {
            requireStatus(moderationCase, ModerationStatus.HIDDEN);
            restoreTarget(moderationCase);
            invalidateCatalogIfObservation(moderationCase);
        }
        return transition(moderationCase, ModerationStatus.OPEN, adminId, requestId, note);
    }

    @Transactional
    public ModerationCaseDetailResponse delete(UUID caseId, UUID adminId, String requestId, String note) {
        ModerationCase moderationCase = requireCase(caseId);
        requireContentCase(moderationCase);
        if (moderationCase.getStatus() != ModerationStatus.DELETED) {
            requireStatus(moderationCase, ModerationStatus.HIDDEN);
            deleteTarget(moderationCase);
            invalidateCatalogIfObservation(moderationCase);
        }
        return transition(moderationCase, ModerationStatus.DELETED, adminId, requestId, note);
    }

    private ModerationCaseDetailResponse transition(
            ModerationCase moderationCase,
            ModerationStatus nextStatus,
            UUID adminId,
            String requestId,
            String note
    ) {
        ModerationStatus previousStatus = moderationCase.getStatus();
        if (previousStatus != nextStatus) {
            moderationCase.changeStatus(nextStatus);
            actionRepository.save(ModerationAction.create(
                    moderationCase,
                    previousStatus,
                    nextStatus,
                    adminId,
                    requestId,
                    note
            ));
        }
        return responseFactory.create(moderationCase);
    }

    private void hideTarget(ModerationCase moderationCase) {
        switch (moderationCase.getTargetType()) {
            case OBSERVATION -> requireObservation(moderationCase).hideByModeration();
            case IDENTIFICATION_OPINION -> requireOpinion(moderationCase).hideByModeration();
            case PROFILE_NICKNAME, PROFILE_PHOTO -> throw invalidCaseType();
        }
    }

    private void restoreTarget(ModerationCase moderationCase) {
        switch (moderationCase.getTargetType()) {
            case OBSERVATION -> requireObservation(moderationCase).restoreByModeration();
            case IDENTIFICATION_OPINION -> requireOpinion(moderationCase).restoreByModeration();
            case PROFILE_NICKNAME, PROFILE_PHOTO -> throw invalidCaseType();
        }
    }

    private void deleteTarget(ModerationCase moderationCase) {
        switch (moderationCase.getTargetType()) {
            case OBSERVATION -> requireObservation(moderationCase).delete();
            case IDENTIFICATION_OPINION -> requireOpinion(moderationCase).delete();
            case PROFILE_NICKNAME, PROFILE_PHOTO -> throw invalidCaseType();
        }
    }

    private void invalidateCatalogIfObservation(ModerationCase moderationCase) {
        if (moderationCase.getTargetType()
                == com.biolog.biologserver.moderation.domain.ModerationTargetType.OBSERVATION) {
            publicCatalogService.invalidateCacheAfterCommit();
        }
    }

    private Observation requireObservation(ModerationCase moderationCase) {
        return observationRepository.findById(UUID.fromString(moderationCase.getTargetId()))
                .orElseThrow(this::targetNotFound);
    }

    private CommunityIdentificationOpinion requireOpinion(ModerationCase moderationCase) {
        return opinionRepository.findById(UUID.fromString(moderationCase.getTargetId()))
                .orElseThrow(this::targetNotFound);
    }

    private ModerationCase requireCase(UUID caseId) {
        return caseRepository.findById(caseId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "신고 사건을 찾을 수 없습니다."
                ));
    }

    private void requireStatus(ModerationCase moderationCase, ModerationStatus required) {
        if (moderationCase.getStatus() != required) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "현재 상태에서는 요청한 처리를 수행할 수 없습니다."
            );
        }
    }

    private void requireContentCase(ModerationCase moderationCase) {
        if (!moderationCase.getTargetType().isContentTarget()) {
            throw invalidCaseType();
        }
    }

    private ResponseStatusException invalidCaseType() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "콘텐츠 신고 사건이 아닙니다.");
    }

    private ResponseStatusException targetNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "처리할 콘텐츠를 찾을 수 없습니다.");
    }

}
