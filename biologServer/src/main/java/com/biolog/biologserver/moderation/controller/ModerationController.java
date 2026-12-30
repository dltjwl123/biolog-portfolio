package com.biolog.biologserver.moderation.controller;

import com.biolog.biologserver.logging.ApiRequestLoggingFilter;
import com.biolog.biologserver.admin.config.AdminSecurityFilter;
import com.biolog.biologserver.moderation.domain.ModerationStatus;
import com.biolog.biologserver.moderation.dto.ModerationActionRequest;
import com.biolog.biologserver.moderation.dto.ModerationCaseDetailResponse;
import com.biolog.biologserver.moderation.dto.ModerationCaseSummaryResponse;
import com.biolog.biologserver.moderation.service.ModerationService;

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
@RequestMapping("/api/internal/moderation/cases")
public class ModerationController {
    private final ModerationService moderationService;

    public ModerationController(ModerationService moderationService) {
        this.moderationService = moderationService;
    }

    @GetMapping
    public List<ModerationCaseSummaryResponse> findAll(
            @RequestParam(defaultValue = "OPEN") ModerationStatus status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "30") int size
    ) {
        return moderationService.findAll(status, page, size);
    }

    @GetMapping("/{caseId}")
    public ModerationCaseDetailResponse find(@PathVariable UUID caseId) {
        return moderationService.find(caseId);
    }

    @PostMapping("/{caseId}/dismiss")
    public ModerationCaseDetailResponse dismiss(
            @PathVariable UUID caseId,
            @Valid @RequestBody(required = false) ModerationActionRequest request,
            HttpServletRequest servletRequest
    ) {
        return moderationService.dismiss(caseId, AdminSecurityFilter.requireAdmin(servletRequest).id(), ApiRequestLoggingFilter.requestId(servletRequest), note(request));
    }

    @PostMapping("/{caseId}/hide")
    public ModerationCaseDetailResponse hide(
            @PathVariable UUID caseId,
            @Valid @RequestBody(required = false) ModerationActionRequest request,
            HttpServletRequest servletRequest
    ) {
        return moderationService.hide(caseId, AdminSecurityFilter.requireAdmin(servletRequest).id(), ApiRequestLoggingFilter.requestId(servletRequest), note(request));
    }

    @PostMapping("/{caseId}/restore")
    public ModerationCaseDetailResponse restore(
            @PathVariable UUID caseId,
            @Valid @RequestBody(required = false) ModerationActionRequest request,
            HttpServletRequest servletRequest
    ) {
        return moderationService.restore(caseId, AdminSecurityFilter.requireAdmin(servletRequest).id(), ApiRequestLoggingFilter.requestId(servletRequest), note(request));
    }

    @PostMapping("/{caseId}/delete")
    public ModerationCaseDetailResponse delete(
            @PathVariable UUID caseId,
            @Valid @RequestBody(required = false) ModerationActionRequest request,
            HttpServletRequest servletRequest
    ) {
        return moderationService.delete(caseId, AdminSecurityFilter.requireAdmin(servletRequest).id(), ApiRequestLoggingFilter.requestId(servletRequest), note(request));
    }

    private static String note(ModerationActionRequest request) {
        return request == null ? null : request.note();
    }
}
