package com.biolog.biologserver.challenge.controller;

import com.biolog.biologserver.auth.common.service.AuthenticatedUserService;
import com.biolog.biologserver.challenge.dto.ChallengeProgressResponse;
import com.biolog.biologserver.challenge.service.ChallengeService;
import com.biolog.biologserver.user.domain.User;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChallengeControllerTests {
    @Test
    void returnsAuthenticatedUsersNonCacheableProgress() {
        AuthenticatedUserService authenticatedUsers = mock(AuthenticatedUserService.class);
        ChallengeService challenges = mock(ChallengeService.class);
        User user = mock(User.class);
        ChallengeProgressResponse progress = new ChallengeProgressResponse(0, 9, List.of());
        when(authenticatedUsers.requireUser("Bearer token")).thenReturn(user);
        when(user.getId()).thenReturn(7);
        when(challenges.findProgress(7)).thenReturn(progress);
        ChallengeController controller = new ChallengeController(
                authenticatedUsers,
                challenges
        );

        ResponseEntity<ChallengeProgressResponse> response = controller.findMine(
                "Bearer token"
        );

        assertEquals(progress, response.getBody());
        assertTrue(response.getHeaders().getCacheControl().contains("no-store"));
        assertTrue(response.getHeaders().getCacheControl().contains("private"));
        verify(authenticatedUsers).requireUser("Bearer token");
    }
}
