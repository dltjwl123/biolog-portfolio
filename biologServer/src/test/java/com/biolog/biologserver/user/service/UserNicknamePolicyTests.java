package com.biolog.biologserver.user.service;

import com.biolog.biologserver.user.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class UserNicknamePolicyTests {
    @Test
    void trimsAndAcceptsAvailableNickname() {
        UserRepository userRepository = mock(UserRepository.class);
        UserNicknamePolicy policy = new UserNicknamePolicy(userRepository);
        when(userRepository.existsByNickname("새관찰자")).thenReturn(false);

        String nickname = policy.normalizeAndRequireAvailable("  새관찰자  ");

        assertThat(nickname).isEqualTo("새관찰자");
        verify(userRepository).existsByNickname("새관찰자");
    }

    @Test
    void rejectsInvalidLengthBeforeCheckingAvailability() {
        UserRepository userRepository = mock(UserRepository.class);
        UserNicknamePolicy policy = new UserNicknamePolicy(userRepository);

        assertThatThrownBy(() -> policy.normalizeAndRequireAvailable(" "))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(userRepository);
    }

    @Test
    void acceptsCurrentNicknameWithoutTreatingItAsDuplicate() {
        UserRepository userRepository = mock(UserRepository.class);
        UserNicknamePolicy policy = new UserNicknamePolicy(userRepository);

        String nickname = policy.normalizeAndRequireAvailableForUser(" 기존닉네임 ", "기존닉네임");

        assertThat(nickname).isEqualTo("기존닉네임");
        verifyNoInteractions(userRepository);
    }

    @Test
    void rejectsNicknameAlreadyUsedByAnotherUser() {
        UserRepository userRepository = mock(UserRepository.class);
        UserNicknamePolicy policy = new UserNicknamePolicy(userRepository);
        when(userRepository.existsByNickname("중복닉네임")).thenReturn(true);

        assertThatThrownBy(() ->
                policy.normalizeAndRequireAvailableForUser("중복닉네임", "기존닉네임"))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }
}
