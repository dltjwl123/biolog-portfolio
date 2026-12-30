package com.biolog.biologserver.observation.controller;

import com.biolog.biologserver.auth.common.service.AuthenticatedUserService;
import com.biolog.biologserver.challenge.dto.ChallengeAwareResponse;
import com.biolog.biologserver.observation.dto.CreateObservationRequest;
import com.biolog.biologserver.observation.dto.ObservationDetailResponse;
import com.biolog.biologserver.observation.dto.ObservationMapResponse;
import com.biolog.biologserver.observation.dto.ObservationResponse;
import com.biolog.biologserver.observation.dto.RecentObservationsResponse;
import com.biolog.biologserver.observation.dto.UpdateObservationRequest;
import com.biolog.biologserver.observation.service.ObservationService;
import com.biolog.biologserver.user.domain.User;

import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.UUID;

@RestController
@RequestMapping("/api/observations")
public class ObservationController {
    private static final Logger log = LoggerFactory.getLogger(ObservationController.class);
    private static final int LARGE_RESULT_WARNING_COUNT = 10_000;
    private static final CacheControl RECENT_PUBLIC_CACHE = CacheControl
            .maxAge(Duration.ofSeconds(15))
            .cachePublic();

    private final AuthenticatedUserService authenticatedUserService;
    private final ObservationService observationService;

    public ObservationController(
            AuthenticatedUserService authenticatedUserService,
            ObservationService observationService
    ) {
        this.authenticatedUserService = authenticatedUserService;
        this.observationService = observationService;
    }

    @PostMapping
    public ChallengeAwareResponse<ObservationResponse> create(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreateObservationRequest request
    ) {
        User user = authenticatedUserService.requireUser(authorization);
        return observationService.save(user, idempotencyKey, request);
    }

    @PatchMapping("/{observationId}")
    public ResponseEntity<Void> update(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @PathVariable UUID observationId,
            @Valid @RequestBody UpdateObservationRequest request
    ) {
        User user = authenticatedUserService.requireUser(authorization);
        observationService.update(user, observationId, request);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{observationId}")
    public ResponseEntity<Void> delete(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @PathVariable UUID observationId
    ) {
        User user = authenticatedUserService.requireUser(authorization);
        observationService.delete(user, observationId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/recent")
    public ResponseEntity<RecentObservationsResponse> findRecent(
            @RequestParam(defaultValue = "20") int limit
    ) {
        return ResponseEntity.ok()
                .cacheControl(RECENT_PUBLIC_CACHE)
                .body(observationService.findRecent(limit));
    }

    @GetMapping("/map")
    public ResponseEntity<ObservationMapResponse> findForMap(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestParam double south,
            @RequestParam double west,
            @RequestParam double north,
            @RequestParam double east,
            @RequestParam double zoom,
            @RequestParam String mode,
            @RequestParam(required = false) String query
    ) {
        User user = authenticatedUserService.findUserIfPresent(authorization);
        Integer currentUserId = user == null ? null : user.getId();
        ObservationMapResponse response = observationService.findForMap(
                currentUserId, south, west, north, east, zoom, mode, query
        );
        if (response.markers().size() >= LARGE_RESULT_WARNING_COUNT) {
            log.warn(
                    "observation_map_large_result authType={} mode={} zoom={} markerCount={}",
                    user == null ? "guest" : "authenticated",
                    mode,
                    zoom,
                    response.markers().size()
            );
        }
        CacheControl cacheControl = user == null
                ? CacheControl.maxAge(Duration.ofSeconds(15)).cachePublic()
                : CacheControl.noStore().cachePrivate();
        return ResponseEntity.ok()
                .cacheControl(cacheControl)
                .varyBy(HttpHeaders.AUTHORIZATION)
                .body(response);
    }

    @GetMapping("/{observationId}")
    public ResponseEntity<ObservationDetailResponse> findDetail(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable UUID observationId
    ) {
        User user = authenticatedUserService.findUserIfPresent(authorization);
        ObservationDetailResponse response = observationService.findDetail(
                user == null ? null : user.getId(), observationId
        );
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore().cachePrivate())
                .body(response);
    }
}
