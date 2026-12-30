package com.biolog.biologserver.user.controller;

import com.biolog.biologserver.auth.common.service.AuthenticatedUserService;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.dto.UserProfileResponse;
import com.biolog.biologserver.user.service.UserNicknameService;
import com.biolog.biologserver.user.service.UserProfileService;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class UserProfileControllerTests {
    @Test
    void publicProfileLookupDoesNotRequireAuthentication() {
        AuthenticatedUserService authenticatedUserService = mock(AuthenticatedUserService.class);
        UserProfileService userProfileService = mock(UserProfileService.class);
        UserNicknameService userNicknameService = mock(UserNicknameService.class);
        UserProfileController controller = new UserProfileController(
                authenticatedUserService,
                userProfileService,
                userNicknameService
        );
        UserProfileResponse expected = new UserProfileResponse(
                17,
                "active-user",
                "관찰자 소개",
                "https://bucket.test/profile.jpg?signature=test",
                "2026-08-31",
                false,
                false
        );
        when(userProfileService.find(17)).thenReturn(expected);

        UserProfileResponse response = controller.find(17);

        assertThat(response).isEqualTo(expected);
        verify(userProfileService).find(17);
        verifyNoInteractions(authenticatedUserService);
    }
}
