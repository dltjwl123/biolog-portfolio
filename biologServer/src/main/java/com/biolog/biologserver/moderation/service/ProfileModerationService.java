package com.biolog.biologserver.moderation.service;

import com.biolog.biologserver.moderation.domain.ModerationAction;
import com.biolog.biologserver.moderation.domain.ModerationCase;
import com.biolog.biologserver.moderation.domain.ModerationStatus;
import com.biolog.biologserver.moderation.domain.ModerationTargetType;
import com.biolog.biologserver.moderation.dto.ModerationCaseDetailResponse;
import com.biolog.biologserver.moderation.dto.ModerationCaseSummaryResponse;
import com.biolog.biologserver.moderation.repository.ModerationActionRepository;
import com.biolog.biologserver.moderation.repository.ModerationCaseRepository;
import com.biolog.biologserver.user.domain.ModerationProfileAlias;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
public class ProfileModerationService {
    private static final int REPLACEMENT_NICKNAME_ATTEMPTS = 20;
    private static final List<ModerationTargetType> PROFILE_TARGET_TYPES = List.of(
            ModerationTargetType.PROFILE_NICKNAME,
            ModerationTargetType.PROFILE_PHOTO
    );

    private final ModerationCaseRepository caseRepository;
    private final ModerationActionRepository actionRepository;
    private final UserRepository userRepository;
    private final ModerationCaseResponseFactory responseFactory;

    public ProfileModerationService(
            ModerationCaseRepository caseRepository,
            ModerationActionRepository actionRepository,
            UserRepository userRepository,
            ModerationCaseResponseFactory responseFactory
    ) {
        this.caseRepository = caseRepository;
        this.actionRepository = actionRepository;
        this.userRepository = userRepository;
        this.responseFactory = responseFactory;
    }

    @Transactional(readOnly = true)
    public List<ModerationCaseSummaryResponse> findAll(ModerationStatus status, int page, int size) {
        if (page < 0 || page > 1000000 || size < 1 || size > 100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "페이지 범위가 올바르지 않습니다.");
        return caseRepository.findAllByStatusAndTargetTypeInOrderByLastReportedAtDesc(status, PROFILE_TARGET_TYPES,
                org.springframework.data.domain.PageRequest.of(page, size)).stream().map(ModerationCaseSummaryResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ModerationCaseDetailResponse find(UUID caseId) {
        return responseFactory.create(requireProfileCase(caseId));
    }

    @Transactional
    public ModerationCaseDetailResponse dismiss(UUID caseId, UUID adminId, String requestId, String note) {
        ModerationCase moderationCase = requireProfileCase(caseId);
        if (moderationCase.getStatus() != ModerationStatus.DISMISSED) {
            requireStatus(moderationCase, ModerationStatus.OPEN);
        }
        return transition(moderationCase, ModerationStatus.DISMISSED, adminId, requestId, note);
    }

    @Transactional
    public ModerationCaseDetailResponse confirm(UUID caseId, UUID adminId, String requestId, String note) {
        ModerationCase moderationCase = requireProfileCase(caseId);
        if (moderationCase.getStatus() != ModerationStatus.ACTIONED) {
            requireStatus(moderationCase, ModerationStatus.OPEN);
            User user = requireUser(moderationCase);
            requireUnchangedTarget(moderationCase, user);
            resetTarget(moderationCase, user);
        }
        return transition(moderationCase, ModerationStatus.ACTIONED, adminId, requestId, note);
    }

    private void resetTarget(ModerationCase moderationCase, User user) {
        switch (moderationCase.getTargetType()) {
            case PROFILE_NICKNAME -> user.resetNicknameByModeration(createUniqueReplacementNickname());
            case PROFILE_PHOTO -> user.resetProfilePhotoByModeration();
            case OBSERVATION, IDENTIFICATION_OPINION -> throw invalidCaseType();
        }
    }

    private void requireUnchangedTarget(ModerationCase moderationCase, User user) {
        String currentValue = switch (moderationCase.getTargetType()) {
            case PROFILE_NICKNAME -> user.getNickname();
            case PROFILE_PHOTO -> user.getProfilePhotoPath();
            case OBSERVATION, IDENTIFICATION_OPINION -> throw invalidCaseType();
        };
        if (currentValue == null || !moderationCase.getTargetId().equals(
                ProfileReportService.createTargetId(user.getId(), currentValue)
        )) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "신고 이후 프로필 항목이 변경되어 조치할 수 없습니다."
            );
        }
    }

    private String createUniqueReplacementNickname() {
        for (int attempt = 0; attempt < REPLACEMENT_NICKNAME_ATTEMPTS; attempt++) {
            String candidate = ModerationProfileAlias.createCandidate();
            if (!userRepository.existsByNickname(candidate)) {
                return candidate;
            }
        }
        throw new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "사용 가능한 대체 닉네임을 생성하지 못했습니다."
        );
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

    private ModerationCase requireProfileCase(UUID caseId) {
        ModerationCase moderationCase = caseRepository.findById(caseId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "신고 사건을 찾을 수 없습니다."
                ));
        if (!moderationCase.getTargetType().isProfileTarget()) {
            throw invalidCaseType();
        }
        return moderationCase;
    }

    private User requireUser(ModerationCase moderationCase) {
        Integer userId = ProfileReportService.userIdFromTargetId(moderationCase.getTargetId());
        return userRepository.findByIdAndDeletedAtIsNull(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "처리할 사용자를 찾을 수 없습니다."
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

    private ResponseStatusException invalidCaseType() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "프로필 신고 사건이 아닙니다.");
    }
}
