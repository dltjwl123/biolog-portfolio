package com.biolog.biologserver.user.service;

import com.biolog.biologserver.auth.common.dto.UserResponse;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UserNicknameService {
    private final UserRepository userRepository;
    private final UserNicknamePolicy nicknamePolicy;
    private final UserProfileService userProfileService;

    public UserNicknameService(
            UserRepository userRepository,
            UserNicknamePolicy nicknamePolicy,
            UserProfileService userProfileService
    ) {
        this.userRepository = userRepository;
        this.nicknamePolicy = nicknamePolicy;
        this.userProfileService = userProfileService;
    }

    @Transactional
    public UserResponse update(Integer userId, String requestedNickname) {
        User user = userRepository.findByIdAndDeletedAtIsNull(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "사용자를 찾을 수 없습니다."
                ));
        String nickname = nicknamePolicy.normalizeAndRequireAvailableForUser(
                requestedNickname,
                user.getNickname()
        );
        if (nickname.equals(user.getNickname())) {
            return userProfileService.toUserResponse(user);
        }

        user.updateNickname(nickname);
        try {
            User savedUser = userRepository.saveAndFlush(user);
            return userProfileService.toUserResponse(savedUser);
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "이미 사용 중인 닉네임입니다."
            );
        }
    }
}
