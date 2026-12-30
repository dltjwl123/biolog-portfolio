package com.biolog.biologserver.auth.email.verification.controller;

import com.biolog.biologserver.auth.email.verification.dto.ConfirmEmailVerificationRequest;
import com.biolog.biologserver.auth.email.verification.dto.EmailVerificationConfirmationResponse;
import com.biolog.biologserver.auth.email.verification.dto.EmailVerificationResponse;
import com.biolog.biologserver.auth.email.verification.dto.SendEmailVerificationRequest;
import com.biolog.biologserver.auth.email.verification.service.EmailVerificationService;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/email-verifications")
public class EmailVerificationController {

    private final EmailVerificationService emailVerificationService;

    public EmailVerificationController(EmailVerificationService emailVerificationService) {
        this.emailVerificationService = emailVerificationService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EmailVerificationResponse sendEmailVerification(
            @Valid @RequestBody SendEmailVerificationRequest request
    ) {
        return emailVerificationService.sendCode(request.email());
    }

    @PostMapping("/confirm")
    public EmailVerificationConfirmationResponse confirmEmailVerification(
            @Valid @RequestBody ConfirmEmailVerificationRequest request
    ) {
        return emailVerificationService.confirmCode(request.email(), request.code());
    }
}
