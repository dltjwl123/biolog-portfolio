package com.biolog.biologserver.moderation.controller;

import com.biolog.biologserver.auth.common.service.AuthenticatedUserService;
import com.biolog.biologserver.moderation.dto.CreateProfileReportRequest;
import com.biolog.biologserver.moderation.dto.CreateReportResponse;
import com.biolog.biologserver.moderation.service.ProfileReportService;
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
@RequestMapping("/api/profile-reports")
public class ProfileReportController {
    private final AuthenticatedUserService authenticatedUserService;
    private final ProfileReportService profileReportService;

    public ProfileReportController(
            AuthenticatedUserService authenticatedUserService,
            ProfileReportService profileReportService
    ) {
        this.authenticatedUserService = authenticatedUserService;
        this.profileReportService = profileReportService;
    }

    @PostMapping
    public ResponseEntity<CreateReportResponse> create(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody CreateProfileReportRequest request
    ) {
        User reporter = authenticatedUserService.requireUser(authorization);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(profileReportService.create(reporter, request));
    }
}
