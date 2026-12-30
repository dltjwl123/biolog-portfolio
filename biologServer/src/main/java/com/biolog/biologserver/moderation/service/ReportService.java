package com.biolog.biologserver.moderation.service;

import com.biolog.biologserver.communityidentification.domain.CommunityIdentificationOpinion;
import com.biolog.biologserver.communityidentification.repository.CommunityIdentificationOpinionRepository;
import com.biolog.biologserver.moderation.domain.ContentReport;
import com.biolog.biologserver.moderation.domain.ModerationCase;
import com.biolog.biologserver.moderation.domain.ModerationStatus;
import com.biolog.biologserver.moderation.domain.ModerationTargetType;
import com.biolog.biologserver.moderation.dto.CreateReportRequest;
import com.biolog.biologserver.moderation.dto.CreateReportResponse;
import com.biolog.biologserver.moderation.repository.ContentReportRepository;
import com.biolog.biologserver.moderation.repository.ModerationCaseRepository;
import com.biolog.biologserver.observation.domain.Observation;
import com.biolog.biologserver.observation.domain.ObservationPhoto;
import com.biolog.biologserver.observation.repository.ObservationRepository;
import com.biolog.biologserver.user.domain.User;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ReportService {
    private final ModerationCaseRepository caseRepository;
    private final ContentReportRepository reportRepository;
    private final ObservationRepository observationRepository;
    private final CommunityIdentificationOpinionRepository opinionRepository;
    private final ObjectMapper objectMapper;

    public ReportService(
            ModerationCaseRepository caseRepository,
            ContentReportRepository reportRepository,
            ObservationRepository observationRepository,
            CommunityIdentificationOpinionRepository opinionRepository,
            ObjectMapper objectMapper
    ) {
        this.caseRepository = caseRepository;
        this.reportRepository = reportRepository;
        this.observationRepository = observationRepository;
        this.opinionRepository = opinionRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public CreateReportResponse create(User reporter, CreateReportRequest request) {
        ReportTarget target = loadTarget(request);
        if (target.ownerId().equals(reporter.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "자신의 콘텐츠는 신고할 수 없습니다.");
        }

        ModerationTargetType targetType = request.targetType().toModerationTargetType();
        ModerationCase moderationCase = caseRepository
                .findByTargetTypeAndTargetId(targetType, target.targetId())
                .orElseGet(() -> ModerationCase.create(
                        targetType,
                        target.targetId(),
                        serializeSnapshot(target.snapshot())
                ));
        if (moderationCase.getStatus() == ModerationStatus.DELETED) {
            throw new ResponseStatusException(HttpStatus.GONE, "이미 삭제된 콘텐츠입니다.");
        }
        if (reportRepository.existsByModerationCaseIdAndReporterId(
                moderationCase.getId(), reporter.getId()
        )) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 접수된 신고입니다.");
        }

        Instant reportedAt = Instant.now();
        moderationCase.registerReport(reportedAt);
        ModerationCase savedCase = caseRepository.save(moderationCase);
        ContentReport report = ContentReport.create(
                savedCase,
                reporter,
                request.reason(),
                request.description()
        );
        reportRepository.save(report);
        return new CreateReportResponse(report.getId(), savedCase.getId());
    }

    private ReportTarget loadTarget(CreateReportRequest request) {
        return switch (request.targetType()) {
            case OBSERVATION -> loadObservation(request.targetId());
            case IDENTIFICATION_OPINION -> loadOpinion(request.targetId());
        };
    }

    private ReportTarget loadObservation(String targetId) {
        UUID observationId = parseUuid(targetId);
        Observation observation = observationRepository.findDetailById(observationId)
                .filter(item -> !item.isDeleted())
                .filter(item -> !item.isInvisible())
                .filter(item -> !item.isModerationHidden())
                .orElseThrow(this::targetNotFound);
        List<String> photoKeys = observation.getPhotos().stream()
                .map(ObservationPhoto::getS3ObjectKey)
                .toList();
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("observerId", observation.getUser().getId());
        snapshot.put("observerNickname", observation.getUser().getNickname());
        snapshot.put("speciesName", observation.getSelectedKoreanName());
        snapshot.put("scientificName", observation.getSelectedScientificNameWithoutAuthor());
        snapshot.put("photoObjectKeys", photoKeys);
        snapshot.put("capturedAt", observation.getCapturedAt().toString());
        snapshot.put("latitude", observation.getLatitude());
        snapshot.put("longitude", observation.getLongitude());
        return new ReportTarget(observation.getUser().getId(), observationId.toString(), snapshot);
    }

    private ReportTarget loadOpinion(String targetId) {
        UUID opinionId = parseUuid(targetId);
        CommunityIdentificationOpinion opinion = opinionRepository.findActiveById(opinionId)
                .filter(item -> !item.getObservation().isDeleted())
                .filter(item -> !item.getObservation().isInvisible())
                .filter(item -> !item.getObservation().isModerationHidden())
                .orElseThrow(this::targetNotFound);
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("identifierId", opinion.getUser().getId());
        snapshot.put("identifierNickname", opinion.getUser().getNickname());
        snapshot.put("observationId", opinion.getObservation().getId());
        snapshot.put("speciesName", opinion.getKoreanName());
        snapshot.put("scientificName", opinion.getScientificName());
        snapshot.put("description", opinion.getDescription());
        return new ReportTarget(opinion.getUser().getId(), opinionId.toString(), snapshot);
    }

    private UUID parseUuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            throw invalidTargetId();
        }
    }

    private String serializeSnapshot(Map<String, Object> snapshot) {
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("신고 스냅샷을 생성하지 못했습니다.", exception);
        }
    }

    private ResponseStatusException invalidTargetId() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "유효한 신고 대상 ID가 필요합니다.");
    }

    private ResponseStatusException targetNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "신고할 수 있는 콘텐츠를 찾을 수 없습니다.");
    }

    private record ReportTarget(Integer ownerId, String targetId, Map<String, Object> snapshot) {
    }
}
