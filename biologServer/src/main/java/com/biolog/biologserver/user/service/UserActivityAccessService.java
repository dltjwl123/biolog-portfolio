package com.biolog.biologserver.user.service;

import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UserActivityAccessService {
    private final UserRepository userRepository;

    public UserActivityAccessService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public void requireAccessible(Integer userId, Integer viewerUserId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "사용자를 찾을 수 없습니다."
                ));
        boolean isOwner = user.getId().equals(viewerUserId);
        if (user.isActivityInvisible() && !isOwner) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "비공개 활동 내역입니다."
            );
        }
    }
}
