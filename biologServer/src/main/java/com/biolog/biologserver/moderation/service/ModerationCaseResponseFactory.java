package com.biolog.biologserver.moderation.service;

import com.biolog.biologserver.moderation.domain.ModerationCase;
import com.biolog.biologserver.moderation.dto.ModerationCaseDetailResponse;
import com.biolog.biologserver.moderation.repository.ContentReportRepository;
import com.biolog.biologserver.moderation.repository.ModerationActionRepository;
import com.biolog.biologserver.moderation.repository.ModerationTargetRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class ModerationCaseResponseFactory {
    private final ContentReportRepository reportRepository;
    private final ModerationActionRepository actionRepository;
    private final ObjectMapper objectMapper;
    private final com.biolog.biologserver.storage.service.SavedImageUrlFactory imageUrls;
    private final ModerationTargetRepository targets;

    public ModerationCaseResponseFactory(
            ContentReportRepository reportRepository,
            ModerationActionRepository actionRepository,
            ObjectMapper objectMapper,
            com.biolog.biologserver.storage.service.SavedImageUrlFactory imageUrls,
            ModerationTargetRepository targets
    ) {
        this.reportRepository = reportRepository;
        this.actionRepository = actionRepository;
        this.objectMapper = objectMapper;
        this.imageUrls = imageUrls;
        this.targets = targets;
    }

    public ModerationCaseDetailResponse create(ModerationCase moderationCase) {
        Map<String, Object> snapshot = parseSnapshot(moderationCase.getSnapshotJson());
        Object ownerValue = snapshot.get(switch (moderationCase.getTargetType()) {
            case OBSERVATION -> "observerId";
            case IDENTIFICATION_OPINION -> "identifierId";
            case PROFILE_NICKNAME, PROFILE_PHOTO -> "userId";
        });
        Integer owner = ownerValue instanceof Number number ? number.intValue() : null;
        java.util.List<String> keys = new java.util.ArrayList<>();
        if (snapshot.get("photoObjectKeys") instanceof java.util.List<?> photos) {
            photos.stream().filter(String.class::isInstance).map(String.class::cast).forEach(keys::add);
        }
        if (snapshot.get("profilePhotoObjectKey") instanceof String key) keys.add(key);
        java.util.List<String> urls = keys.stream().map(imageUrls::create).filter(java.util.Objects::nonNull)
                .map(java.net.URI::toString).toList();
        boolean available = false;
        boolean changed = false;
        if (moderationCase.getTargetType().isContentTarget()) {
            available = targets.existsActiveContent(moderationCase.getTargetType(), java.util.UUID.fromString(moderationCase.getTargetId()));
        } else if (owner != null) {
            var profile = targets.findActiveProfileValue(moderationCase.getTargetType(), owner);
            available = profile.isPresent();
            changed = available && (profile.get().value() == null || !moderationCase.getTargetId()
                    .equals(ProfileReportService.createTargetId(owner, profile.get().value())));
        }
        return ModerationCaseDetailResponse.from(
                moderationCase,
                snapshot,
                reportRepository.findAllByModerationCaseIdOrderByCreatedAtAsc(moderationCase.getId()),
                actionRepository.findAllByModerationCaseIdOrderByCreatedAtAsc(moderationCase.getId())
        ).withTarget(owner, urls, available, changed);
    }

    private Map<String, Object> parseSnapshot(String snapshotJson) {
        try {
            return objectMapper.readValue(
                    snapshotJson,
                    new TypeReference<Map<String, Object>>() { }
            );
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("저장된 신고 스냅샷을 해석하지 못했습니다.", exception);
        }
    }
}
