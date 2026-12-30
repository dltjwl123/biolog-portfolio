package com.biolog.biologserver.auth.google.controller;

import com.biolog.biologserver.auth.common.dto.AuthResponse;
import com.biolog.biologserver.auth.google.dto.CompleteGoogleRegistrationRequest;
import com.biolog.biologserver.auth.google.dto.GoogleLoginRequest;
import com.biolog.biologserver.auth.google.dto.GoogleLoginResponse;
import com.biolog.biologserver.auth.google.service.GoogleAuthService;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/google")
public class GoogleAuthController {

    private final GoogleAuthService googleAuthService;

    public GoogleAuthController(GoogleAuthService googleAuthService) {
        this.googleAuthService = googleAuthService;
    }

    @PostMapping
    public GoogleLoginResponse googleLogin(@Valid @RequestBody GoogleLoginRequest request) {
        return googleAuthService.login(request.idToken());
    }

    @PostMapping("/complete")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse completeGoogleRegistration(
            @Valid @RequestBody CompleteGoogleRegistrationRequest request
    ) {
        return googleAuthService.completeRegistration(
                request.registrationToken(),
                request.nickname(),
                request.description(),
                request.recoveryEmail(),
                request.acceptedTermIds()
        );
    }
}
