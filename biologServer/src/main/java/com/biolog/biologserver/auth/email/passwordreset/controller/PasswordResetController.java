package com.biolog.biologserver.auth.email.passwordreset.controller;

import com.biolog.biologserver.auth.email.passwordreset.dto.CompletePasswordResetRequest;
import com.biolog.biologserver.auth.email.passwordreset.dto.PasswordResetCodeConfirmationRequest;
import com.biolog.biologserver.auth.email.passwordreset.dto.PasswordResetCodeRequest;
import com.biolog.biologserver.auth.email.passwordreset.dto.PasswordResetCodeResponse;
import com.biolog.biologserver.auth.email.passwordreset.dto.PasswordResetConfirmationResponse;
import com.biolog.biologserver.auth.email.passwordreset.service.PasswordResetService;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/password-resets")
public class PasswordResetController {

    private final PasswordResetService passwordResetService;

    public PasswordResetController(PasswordResetService passwordResetService) {
        this.passwordResetService = passwordResetService;
    }

    @PostMapping("/code")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public PasswordResetCodeResponse requestCode(
            @Valid @RequestBody PasswordResetCodeRequest request
    ) {
        return passwordResetService.requestCode(request.email());
    }

    @PostMapping("/code/confirm")
    public PasswordResetConfirmationResponse confirmCode(
            @Valid @RequestBody PasswordResetCodeConfirmationRequest request
    ) {
        return passwordResetService.confirmCode(request.email(), request.code());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@Valid @RequestBody CompletePasswordResetRequest request) {
        passwordResetService.resetPassword(request.resetToken(), request.newPassword());
    }
}
