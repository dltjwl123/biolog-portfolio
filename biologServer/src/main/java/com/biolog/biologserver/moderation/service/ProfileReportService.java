package com.biolog.biologserver.moderation.service;

import com.biolog.biologserver.moderation.domain.ContentReport;
import com.biolog.biologserver.moderation.domain.ModerationCase;
import com.biolog.biologserver.moderation.domain.ModerationStatus;
import com.biolog.biologserver.moderation.domain.ModerationTargetType;
import com.biolog.biologserver.moderation.domain.ProfileReportField;
import com.biolog.biologserver.moderation.dto.CreateProfileReportRequest;
import com.biolog.biologserver.moderation.dto.CreateReportResponse;
import com.biolog.biologserver.moderation.repository.ContentReportRepository;
import com.biolog.biologserver.moderation.repository.ModerationCaseRepository;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class ProfileReportService {
    private final ModerationCaseRepository caseRepository;
    private final ContentReportRepository reportRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    public ProfileReportService(
            ModerationCaseRepository caseRepository,
            ContentReportRepository reportRepository,
            UserRepository userRepository,
            ObjectMapper objectMapper
    ) {
        this.caseRepository = caseRepository;
        this.reportRepository = reportRepository;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public CreateReportResponse create(User reporter, CreateProfileReportRequest request) {
        User target = userRepository.findByIdAndDeletedAtIsNull(request.userId())
                .orElseThrow(this::targetNotFound);
        if (target.getId().equals(reporter.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "자신의 프로필은 신고할 수 없습니다.");
        }

        ProfileTarget profileTarget = createTarget(target, request.field());
        ModerationCase moderationCase = caseRepository
                .findByTargetTypeAndTargetId(profileTarget.targetType(), profileTarget.targetId())
                .orElseGet(() -> ModerationCase.create(
                        profileTarget.targetType(),
                        profileTarget.targetId(),
                        serializeSnapshot(profileTarget.snapshot())
                ));
        if (moderationCase.getStatus() == ModerationStatus.ACTIONED) {
            throw new ResponseStatusException(HttpStatus.GONE, "이미 조치된 프로필 항목입니다.");
        }
        if (reportRepository.existsByModerationCaseIdAndReporterId(
                moderationCase.getId(), reporter.getId()
        )) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 접수된 신고입니다.");
        }

        moderationCase.registerReport(Instant.now());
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

    public static String createTargetId(Integer userId, String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            String fingerprint = Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
            return userId + ":" + fingerprint;
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256을 사용할 수 없습니다.", exception);
        }
    }

    public static Integer userIdFromTargetId(String targetId) {
        int separatorIndex = targetId.indexOf(':');
        if (separatorIndex <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "유효하지 않은 프로필 사건입니다.");
        }
        try {
            return Integer.valueOf(targetId.substring(0, separatorIndex));
        } catch (NumberFormatException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "유효하지 않은 프로필 사건입니다.");
        }
    }

    private ProfileTarget createTarget(User user, ProfileReportField field) {
        ModerationTargetType targetType = field.toModerationTargetType();
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("userId", user.getId());

        String value;
        if (field == ProfileReportField.NICKNAME) {
            value = user.getNickname();
            snapshot.put("nickname", value);
        } else {
            value = user.getProfilePhotoPath();
            if (value == null || value.isBlank()) {
                throw targetNotFound();
            }
            snapshot.put("profilePhotoObjectKey", value);
        }
        return new ProfileTarget(targetType, createTargetId(user.getId(), value), snapshot);
    }

    private String serializeSnapshot(Map<String, Object> snapshot) {
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("신고 스냅샷을 생성하지 못했습니다.", exception);
        }
    }

    private ResponseStatusException targetNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "신고할 수 있는 프로필 항목을 찾을 수 없습니다.");
    }

    private record ProfileTarget(
            ModerationTargetType targetType,
            String targetId,
            Map<String, Object> snapshot
    ) {
    }
}
