package com.biolog.biologserver.user.service;

import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserActivityAccessServiceTests {
    @Test
    void allowsPublicActivityForGuest() {
        UserRepository userRepository = mock(UserRepository.class);
        User user = user(7, false);
        when(userRepository.findById(7)).thenReturn(Optional.of(user));
        UserActivityAccessService service = new UserActivityAccessService(userRepository);

        assertThatCode(() -> service.requireAccessible(7, null)).doesNotThrowAnyException();
    }

    @Test
    void allowsOwnerToReadInvisibleActivity() {
        UserRepository userRepository = mock(UserRepository.class);
        User user = user(7, true);
        when(userRepository.findById(7)).thenReturn(Optional.of(user));
        UserActivityAccessService service = new UserActivityAccessService(userRepository);

        assertThatCode(() -> service.requireAccessible(7, 7)).doesNotThrowAnyException();
    }

    @Test
    void rejectsAnotherViewerForInvisibleActivity() {
        UserRepository userRepository = mock(UserRepository.class);
        User user = user(7, true);
        when(userRepository.findById(7)).thenReturn(Optional.of(user));
        UserActivityAccessService service = new UserActivityAccessService(userRepository);

        assertThatThrownBy(() -> service.requireAccessible(7, 9))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN)
                );
    }

    @Test
    void rejectsMissingUser() {
        UserRepository userRepository = mock(UserRepository.class);
        when(userRepository.findById(7)).thenReturn(Optional.empty());
        UserActivityAccessService service = new UserActivityAccessService(userRepository);

        assertThatThrownBy(() -> service.requireAccessible(7, null))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND)
                );
    }

    private static User user(int id, boolean isActivityInvisible) {
        User user = mock(User.class);
        when(user.getId()).thenReturn(id);
        when(user.isActivityInvisible()).thenReturn(isActivityInvisible);
        return user;
    }
}
