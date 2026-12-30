package com.biolog.biologserver.challenge.controller;

import com.biolog.biologserver.auth.common.service.AuthenticatedUserService;
import com.biolog.biologserver.challenge.dto.ChallengeProgressResponse;
import com.biolog.biologserver.challenge.service.ChallengeService;
import com.biolog.biologserver.user.domain.User;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/me/challenges")
public class ChallengeController {
    private final AuthenticatedUserService authenticatedUserService;
    private final ChallengeService challengeService;

    public ChallengeController(
            AuthenticatedUserService authenticatedUserService,
            ChallengeService challengeService
    ) {
        this.authenticatedUserService = authenticatedUserService;
        this.challengeService = challengeService;
    }

    @GetMapping
    public ResponseEntity<ChallengeProgressResponse> findMine(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization
    ) {
        User user = authenticatedUserService.requireUser(authorization);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore().cachePrivate())
                .body(challengeService.findProgress(user.getId()));
    }
}
