package com.biolog.biologserver.auth.naver.controller;

import com.biolog.biologserver.auth.common.dto.AuthResponse;
import com.biolog.biologserver.auth.naver.dto.CompleteNaverRegistrationRequest;
import com.biolog.biologserver.auth.naver.dto.NaverLoginRequest;
import com.biolog.biologserver.auth.naver.dto.NaverLoginResponse;
import com.biolog.biologserver.auth.naver.service.NaverAuthService;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/naver")
public class NaverAuthController {

    private final NaverAuthService naverAuthService;

    public NaverAuthController(NaverAuthService naverAuthService) {
        this.naverAuthService = naverAuthService;
    }

    @PostMapping
    public NaverLoginResponse naverLogin(@Valid @RequestBody NaverLoginRequest request) {
        return naverAuthService.login(request.accessToken());
    }

    @PostMapping("/complete")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse completeNaverRegistration(
            @Valid @RequestBody CompleteNaverRegistrationRequest request
    ) {
        return naverAuthService.completeRegistration(
                request.registrationToken(),
                request.nickname(),
                request.description(),
                request.recoveryEmail(),
                request.acceptedTermIds()
        );
    }
}
