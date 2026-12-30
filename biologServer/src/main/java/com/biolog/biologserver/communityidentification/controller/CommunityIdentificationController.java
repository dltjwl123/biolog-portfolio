package com.biolog.biologserver.communityidentification.controller;

import com.biolog.biologserver.auth.common.service.AuthenticatedUserService;
import com.biolog.biologserver.challenge.dto.ChallengeAwareResponse;
import com.biolog.biologserver.communityidentification.dto.CommunityIdentificationOpinionResponse;
import com.biolog.biologserver.communityidentification.dto.CommunityIdentificationOpinionsResponse;
import com.biolog.biologserver.communityidentification.dto.SaveCommunityIdentificationOpinionRequest;
import com.biolog.biologserver.communityidentification.service.CommunityIdentificationService;
import com.biolog.biologserver.user.domain.User;

import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/observations/{observationId}/identification-opinions")
public class CommunityIdentificationController {
    private final AuthenticatedUserService authenticatedUserService;
    private final CommunityIdentificationService service;

    public CommunityIdentificationController(
            AuthenticatedUserService authenticatedUserService,
            CommunityIdentificationService service
    ) {
        this.authenticatedUserService = authenticatedUserService;
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<CommunityIdentificationOpinionsResponse> findAll(
            @PathVariable UUID observationId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorization,
            @RequestParam(required = false) String cursor
    ) {
        User user = authenticatedUserService.findUserIfPresent(authorization);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore().cachePrivate())
                .varyBy(HttpHeaders.AUTHORIZATION)
                .body(service.findAll(
                        observationId,
                        user == null ? null : user.getId(),
                        cursor
                ));
    }

    @PostMapping
    public ResponseEntity<ChallengeAwareResponse<CommunityIdentificationOpinionResponse>> create(
            @PathVariable UUID observationId,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody SaveCommunityIdentificationOpinionRequest request
    ) {
        User user = authenticatedUserService.requireUser(authorization);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(observationId, user, request));
    }

    @PutMapping("/{opinionId}")
    public CommunityIdentificationOpinionResponse update(
            @PathVariable UUID observationId,
            @PathVariable UUID opinionId,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody SaveCommunityIdentificationOpinionRequest request
    ) {
        User user = authenticatedUserService.requireUser(authorization);
        return service.update(observationId, opinionId, user, request);
    }

    @DeleteMapping("/{opinionId}")
    public ResponseEntity<Void> delete(
            @PathVariable UUID observationId,
            @PathVariable UUID opinionId,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization
    ) {
        User user = authenticatedUserService.requireUser(authorization);
        service.delete(observationId, opinionId, user);
        return ResponseEntity.noContent().build();
    }
}
