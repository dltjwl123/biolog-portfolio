package com.biolog.biologserver.user.service;

import com.biolog.biologserver.auth.common.dto.UserResponse;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserNicknameServiceTests {
    @Test
    void updatesNicknameAndReturnsFreshUserResponse() {
        UserRepository userRepository = mock(UserRepository.class);
        UserNicknamePolicy nicknamePolicy = mock(UserNicknamePolicy.class);
        UserProfileService userProfileService = mock(UserProfileService.class);
        UserNicknameService service = new UserNicknameService(
                userRepository,
                nicknamePolicy,
                userProfileService
        );
        User user = User.socialUser("기존닉네임", "소개", "nickname@example.com");
        UserResponse expected = new UserResponse(7, null, "새닉네임", "소개", null, "2026-09-19", false);
        when(userRepository.findByIdAndDeletedAtIsNull(7)).thenReturn(Optional.of(user));
        when(nicknamePolicy.normalizeAndRequireAvailableForUser(" 새닉네임 ", "기존닉네임"))
                .thenReturn("새닉네임");
        when(userRepository.saveAndFlush(user)).thenReturn(user);
        when(userProfileService.toUserResponse(user)).thenReturn(expected);

        UserResponse response = service.update(7, " 새닉네임 ");

        assertThat(user.getNickname()).isEqualTo("새닉네임");
        assertThat(response).isEqualTo(expected);
        verify(userRepository).saveAndFlush(user);
    }

    @Test
    void returnsConflictWhenConcurrentRequestTakesNicknameAtFlush() {
        UserRepository userRepository = mock(UserRepository.class);
        UserNicknamePolicy nicknamePolicy = mock(UserNicknamePolicy.class);
        UserProfileService userProfileService = mock(UserProfileService.class);
        UserNicknameService service = new UserNicknameService(
                userRepository,
                nicknamePolicy,
                userProfileService
        );
        User user = User.socialUser("기존닉네임", "소개", "nickname@example.com");
        when(userRepository.findByIdAndDeletedAtIsNull(7)).thenReturn(Optional.of(user));
        when(nicknamePolicy.normalizeAndRequireAvailableForUser("동시선점", "기존닉네임"))
                .thenReturn("동시선점");
        when(userRepository.saveAndFlush(user))
                .thenThrow(new DataIntegrityViolationException("unique constraint"));

        assertThatThrownBy(() -> service.update(7, "동시선점"))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception -> {
                    assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(exception.getReason()).isEqualTo("이미 사용 중인 닉네임입니다.");
                });
    }
}
