package com.biolog.biologserver.auth.email.verification.controller;

import com.biolog.biologserver.auth.email.verification.domain.EmailVerificationPurpose;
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
@RequestMapping("/api/auth/recovery-email-verifications")
public class RecoveryEmailVerificationController {

    private final EmailVerificationService emailVerificationService;

    public RecoveryEmailVerificationController(EmailVerificationService emailVerificationService) {
        this.emailVerificationService = emailVerificationService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EmailVerificationResponse sendRecoveryEmailVerification(
            @Valid @RequestBody SendEmailVerificationRequest request
    ) {
        return emailVerificationService.sendCode(
                request.email(),
                EmailVerificationPurpose.RECOVERY_EMAIL_REGISTRATION
        );
    }

    @PostMapping("/confirm")
    public EmailVerificationConfirmationResponse confirmRecoveryEmailVerification(
            @Valid @RequestBody ConfirmEmailVerificationRequest request
    ) {
        return emailVerificationService.confirmCode(
                request.email(),
                request.code(),
                EmailVerificationPurpose.RECOVERY_EMAIL_REGISTRATION
        );
    }
}
