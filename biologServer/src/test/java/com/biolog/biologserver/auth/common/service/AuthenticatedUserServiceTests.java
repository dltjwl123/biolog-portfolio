package com.biolog.biologserver.auth.common.service;

import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class AuthenticatedUserServiceTests {

    @Test
    void returnsGuestOnlyWhenAuthorizationHeaderIsMissing() {
        JwtService jwtService = mock(JwtService.class);
        UserRepository userRepository = mock(UserRepository.class);
        AuthenticatedUserService service = new AuthenticatedUserService(jwtService, userRepository, mock(TokenSessionStore.class));

        assertThat(service.findUserIfPresent(null)).isNull();
        verifyNoInteractions(jwtService, userRepository, mock(TokenSessionStore.class));
    }

    @Test
    void rejectsBlankAuthorizationHeader() {
        AuthenticatedUserService service = new AuthenticatedUserService(
                mock(JwtService.class),
                mock(UserRepository.class), mock(TokenSessionStore.class)
        );

        assertThatThrownBy(() -> service.findUserIfPresent(" "))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED)
                );
    }
}
