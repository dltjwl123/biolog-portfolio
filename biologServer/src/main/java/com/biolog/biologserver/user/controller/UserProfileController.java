package com.biolog.biologserver.user.controller;

import com.biolog.biologserver.auth.common.dto.UserResponse;
import com.biolog.biologserver.auth.common.service.AuthenticatedUserService;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.dto.UserProfileResponse;
import com.biolog.biologserver.user.dto.UpdateNicknameRequest;
import com.biolog.biologserver.user.service.UserNicknameService;
import com.biolog.biologserver.user.service.UserProfileService;

import jakarta.validation.Valid;

import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserProfileController {
    private final AuthenticatedUserService authenticatedUserService;
    private final UserProfileService userProfileService;
    private final UserNicknameService userNicknameService;

    public UserProfileController(
            AuthenticatedUserService authenticatedUserService,
            UserProfileService userProfileService,
            UserNicknameService userNicknameService
    ) {
        this.authenticatedUserService = authenticatedUserService;
        this.userProfileService = userProfileService;
        this.userNicknameService = userNicknameService;
    }

    @GetMapping("/me")
    public UserResponse findMe(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        User user = authenticatedUserService.requireUser(authorization);
        return userProfileService.toUserResponse(user);
    }

    @GetMapping("/{userId}")
    public UserProfileResponse find(@PathVariable Integer userId) {
        return userProfileService.find(userId);
    }

    @PatchMapping("/me/nickname")
    public UserResponse updateNickname(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody UpdateNicknameRequest request
    ) {
        User user = authenticatedUserService.requireUser(authorization);
        return userNicknameService.update(user.getId(), request.nickname());
    }
}
