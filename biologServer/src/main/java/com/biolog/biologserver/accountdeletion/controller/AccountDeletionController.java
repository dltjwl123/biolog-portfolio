package com.biolog.biologserver.accountdeletion.controller;

import com.biolog.biologserver.accountdeletion.dto.AccountDeletionRequest;
import com.biolog.biologserver.accountdeletion.dto.AccountDeletionVerificationRequest;
import com.biolog.biologserver.accountdeletion.service.AccountDeletionRequestService;
import com.biolog.biologserver.auth.email.verification.dto.EmailVerificationResponse;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/account-deletion")
public class AccountDeletionController {

    private final AccountDeletionRequestService accountDeletionRequestService;

    public AccountDeletionController(AccountDeletionRequestService accountDeletionRequestService) {
        this.accountDeletionRequestService = accountDeletionRequestService;
    }

    @PostMapping("/verifications")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public EmailVerificationResponse sendVerificationCode(
            @Valid @RequestBody AccountDeletionVerificationRequest request
    ) {
        return accountDeletionRequestService.sendVerificationCode(
                request.nickname(),
                request.recoveryEmail()
        );
    }

    @PostMapping("/requests")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void submit(@Valid @RequestBody AccountDeletionRequest request) {
        accountDeletionRequestService.submit(request);
    }
}
