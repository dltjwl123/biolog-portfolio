package com.biolog.biologserver.auth.apple.controller;

import com.biolog.biologserver.auth.common.dto.AuthResponse;
import com.biolog.biologserver.auth.apple.dto.CompleteAppleRegistrationRequest;
import com.biolog.biologserver.auth.apple.dto.AppleLoginRequest;
import com.biolog.biologserver.auth.apple.dto.AppleLoginResponse;
import com.biolog.biologserver.auth.apple.service.AppleAuthService;
import com.biolog.biologserver.auth.apple.service.AppleLoginChallengeService;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/apple")
public class AppleAuthController {

    private final AppleLoginChallengeService challenges;

    private final AppleAuthService appleAuthService;

    public AppleAuthController(AppleAuthService appleAuthService, AppleLoginChallengeService challenges) {
        this.appleAuthService = appleAuthService;
        this.challenges = challenges;
    }

    public record ChallengeResponse(String nonce) {}

    @PostMapping("/challenge")
    public ChallengeResponse createChallenge() {
        return new ChallengeResponse(challenges.create());
    }

    @PostMapping
    public AppleLoginResponse appleLogin(@Valid @RequestBody AppleLoginRequest request) {
        return appleAuthService.login(request.idToken(), request.nonce(), request.authorizationCode());
    }

    @PostMapping("/complete")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse completeAppleRegistration(
            @Valid @RequestBody CompleteAppleRegistrationRequest request
    ) {
        return appleAuthService.completeRegistration(
                request.registrationToken(),
                request.nickname(),
                request.description(),
                request.recoveryEmail(),
                request.acceptedTermIds()
        );
    }
}
