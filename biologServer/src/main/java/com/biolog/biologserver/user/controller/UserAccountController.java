package com.biolog.biologserver.user.controller;

import com.biolog.biologserver.auth.common.service.AuthenticatedUserService;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.dto.UserDeactivationRequest;
import com.biolog.biologserver.user.dto.UserPasswordChangeRequest;
import com.biolog.biologserver.user.service.UserDeactivationService;
import com.biolog.biologserver.user.service.UserPasswordService;

import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserAccountController {

    private final AuthenticatedUserService authenticatedUserService;
    private final UserDeactivationService userDeactivationService;
    private final UserPasswordService userPasswordService;

    public UserAccountController(
            AuthenticatedUserService authenticatedUserService,
            UserDeactivationService userDeactivationService,
            UserPasswordService userPasswordService
    ) {
        this.authenticatedUserService = authenticatedUserService;
        this.userDeactivationService = userDeactivationService;
        this.userPasswordService = userPasswordService;
    }

    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivate(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody UserDeactivationRequest request
    ) {
        User user = authenticatedUserService.requireUser(authorization);
        userDeactivationService.deactivate(user.getId(), request.nickname());
    }

    @PatchMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody UserPasswordChangeRequest request
    ) {
        User user = authenticatedUserService.requireUser(authorization);
        userPasswordService.changePassword(
                user.getId(),
                request.currentPassword(),
                request.newPassword()
        );
    }
}
