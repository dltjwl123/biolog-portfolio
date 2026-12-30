package com.biolog.biologserver.auth.email.controller;

import com.biolog.biologserver.auth.common.dto.AuthResponse;
import com.biolog.biologserver.auth.email.dto.EmailAvailabilityResponse;
import com.biolog.biologserver.auth.email.dto.EmailLoginRequest;
import com.biolog.biologserver.auth.email.dto.EmailSignUpRequest;
import com.biolog.biologserver.auth.email.service.EmailAuthService;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/auth")
public class EmailAuthController {

    private final EmailAuthService emailAuthService;

    public EmailAuthController(EmailAuthService emailAuthService) {
        this.emailAuthService = emailAuthService;
    }

    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse signUp(@Valid @RequestBody EmailSignUpRequest request) {
        return emailAuthService.signUp(request);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody EmailLoginRequest request) {
        return emailAuthService.login(request);
    }

    @GetMapping("/email-availability")
    public EmailAvailabilityResponse emailAvailability(
            @RequestParam @NotBlank @Email @Size(max = 254) String email
    ) {
        return new EmailAvailabilityResponse(emailAuthService.isEmailAvailable(email));
    }
}
