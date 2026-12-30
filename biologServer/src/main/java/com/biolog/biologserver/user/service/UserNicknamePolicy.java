package com.biolog.biologserver.user.service;

import com.biolog.biologserver.user.domain.ModerationProfileAlias;
import com.biolog.biologserver.user.repository.UserRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class UserNicknamePolicy {
    public static final int MIN_LENGTH = 2;
    public static final int MAX_LENGTH = 20;

    private final UserRepository userRepository;

    public UserNicknamePolicy(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public String normalizeAndRequireAvailable(String requestedNickname) {
        String nickname = normalize(requestedNickname);
        if (ModerationProfileAlias.isReserved(nickname)
                || userRepository.existsByNickname(nickname)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 사용 중인 닉네임입니다.");
        }
        return nickname;
    }

    public String normalizeAndRequireAvailableForUser(
            String requestedNickname,
            String currentNickname
    ) {
        String nickname = normalize(requestedNickname);
        if (nickname.equals(currentNickname)) {
            return nickname;
        }
        if (ModerationProfileAlias.isReserved(nickname)
                || userRepository.existsByNickname(nickname)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 사용 중인 닉네임입니다.");
        }
        return nickname;
    }

    private String normalize(String requestedNickname) {
        String nickname = requestedNickname == null ? "" : requestedNickname.trim();
        if (nickname.length() < MIN_LENGTH || nickname.length() > MAX_LENGTH) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "닉네임은 2자 이상 20자 이하로 입력해주세요."
            );
        }
        return nickname;
    }
}
