package com.biolog.biologserver.moderation.controller;

import com.biolog.biologserver.logging.ApiRequestLoggingFilter;
import com.biolog.biologserver.admin.config.AdminSecurityFilter;
import com.biolog.biologserver.moderation.domain.ModerationStatus;
import com.biolog.biologserver.moderation.dto.ModerationActionRequest;
import com.biolog.biologserver.moderation.dto.ModerationCaseDetailResponse;
import com.biolog.biologserver.moderation.dto.ModerationCaseSummaryResponse;
import com.biolog.biologserver.moderation.service.ProfileModerationService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/internal/moderation/profile-cases")
public class ProfileModerationController {
    private final ProfileModerationService profileModerationService;

    public ProfileModerationController(ProfileModerationService profileModerationService) {
        this.profileModerationService = profileModerationService;
    }

    @GetMapping
    public List<ModerationCaseSummaryResponse> findAll(
            @RequestParam(defaultValue = "OPEN") ModerationStatus status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "30") int size
    ) {
        return profileModerationService.findAll(status, page, size);
    }

    @GetMapping("/{caseId}")
    public ModerationCaseDetailResponse find(@PathVariable UUID caseId) {
        return profileModerationService.find(caseId);
    }

    @PostMapping("/{caseId}/dismiss")
    public ModerationCaseDetailResponse dismiss(
            @PathVariable UUID caseId,
            @Valid @RequestBody(required = false) ModerationActionRequest request,
            HttpServletRequest servletRequest
    ) {
        return profileModerationService.dismiss(
                caseId,
                AdminSecurityFilter.requireAdmin(servletRequest).id(),
                ApiRequestLoggingFilter.requestId(servletRequest),
                note(request)
        );
    }

    @PostMapping("/{caseId}/confirm")
    public ModerationCaseDetailResponse confirm(
            @PathVariable UUID caseId,
            @Valid @RequestBody(required = false) ModerationActionRequest request,
            HttpServletRequest servletRequest
    ) {
        return profileModerationService.confirm(
                caseId,
                AdminSecurityFilter.requireAdmin(servletRequest).id(),
                ApiRequestLoggingFilter.requestId(servletRequest),
                note(request)
        );
    }

    private static String note(ModerationActionRequest request) {
        return request == null ? null : request.note();
    }
}
