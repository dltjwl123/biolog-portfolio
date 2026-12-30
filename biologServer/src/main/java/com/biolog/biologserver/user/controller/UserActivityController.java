package com.biolog.biologserver.user.controller;

import com.biolog.biologserver.auth.common.service.AuthenticatedUserService;
import com.biolog.biologserver.communityidentification.dto.MyIdentificationOpinionsPreview;
import com.biolog.biologserver.communityidentification.dto.MyIdentificationOpinionsResponse;
import com.biolog.biologserver.communityidentification.service.MyIdentificationOpinionService;
import com.biolog.biologserver.observation.dto.ObservationCollectionPreview;
import com.biolog.biologserver.observation.dto.ObservationCollectionResponse;
import com.biolog.biologserver.observation.dto.ObservationCollectionSpeciesResponse;
import com.biolog.biologserver.observation.service.ObservationService;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.dto.UserActivityPreviewResponse;
import com.biolog.biologserver.user.service.UserActivityAccessService;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/{userId}")
public class UserActivityController {
    private final AuthenticatedUserService authenticatedUserService;
    private final UserActivityAccessService accessService;
    private final ObservationService observationService;
    private final MyIdentificationOpinionService opinionService;

    public UserActivityController(
            AuthenticatedUserService authenticatedUserService,
            UserActivityAccessService accessService,
            ObservationService observationService,
            MyIdentificationOpinionService opinionService
    ) {
        this.authenticatedUserService = authenticatedUserService;
        this.accessService = accessService;
        this.observationService = observationService;
        this.opinionService = opinionService;
    }

    @GetMapping("/collection")
    public ResponseEntity<ObservationCollectionResponse> findCollection(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Integer userId,
            @RequestParam(required = false) String cursor
    ) {
        Integer viewerUserId = viewerUserId(authorization);
        accessService.requireAccessible(userId, viewerUserId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore().cachePrivate())
                .body(observationService.findCollection(userId, viewerUserId, cursor));
    }

    @GetMapping("/activity-preview")
    public ResponseEntity<UserActivityPreviewResponse> findActivityPreview(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Integer userId
    ) {
        Integer viewerUserId = viewerUserId(authorization);
        accessService.requireAccessible(userId, viewerUserId);
        ObservationCollectionPreview collection = observationService
                .findCollectionPreview(userId, viewerUserId);
        MyIdentificationOpinionsPreview opinions = opinionService
                .findPreviewByUserId(userId, viewerUserId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore().cachePrivate())
                .body(UserActivityPreviewResponse.from(collection, opinions));
    }

    @GetMapping("/collection/species")
    public ResponseEntity<ObservationCollectionSpeciesResponse> findCollectionSpecies(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Integer userId,
            @RequestParam String scientificName,
            @RequestParam(required = false) String cursor
    ) {
        Integer viewerUserId = viewerUserId(authorization);
        accessService.requireAccessible(userId, viewerUserId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore().cachePrivate())
                .body(observationService.findCollectionSpecies(
                        userId,
                        viewerUserId,
                        scientificName,
                        cursor
                ));
    }

    @GetMapping("/identification-opinions")
    public ResponseEntity<MyIdentificationOpinionsResponse> findIdentificationOpinions(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Integer userId,
            @RequestParam(required = false) String cursor
    ) {
        Integer viewerUserId = viewerUserId(authorization);
        accessService.requireAccessible(userId, viewerUserId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore().cachePrivate())
                .body(opinionService.findByUserId(userId, viewerUserId, cursor));
    }

    private Integer viewerUserId(String authorization) {
        User viewer = authenticatedUserService.findUserIfPresent(authorization);
        return viewer == null ? null : viewer.getId();
    }
}
