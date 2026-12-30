package com.biolog.biologserver.moderation.controller;

import com.biolog.biologserver.auth.common.service.AuthenticatedUserService;
import com.biolog.biologserver.moderation.dto.CreateReportRequest;
import com.biolog.biologserver.moderation.dto.CreateReportResponse;
import com.biolog.biologserver.moderation.service.ReportService;
import com.biolog.biologserver.user.domain.User;

import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
public class ReportController {
    private final AuthenticatedUserService authenticatedUserService;
    private final ReportService reportService;

    public ReportController(
            AuthenticatedUserService authenticatedUserService,
            ReportService reportService
    ) {
        this.authenticatedUserService = authenticatedUserService;
        this.reportService = reportService;
    }

    @PostMapping
    public ResponseEntity<CreateReportResponse> create(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody CreateReportRequest request
    ) {
        User reporter = authenticatedUserService.requireUser(authorization);
        return ResponseEntity.status(HttpStatus.CREATED).body(reportService.create(reporter, request));
    }
}
