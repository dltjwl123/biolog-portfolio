package com.biolog.biologserver.user.service;

import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;

@Service
public class UserPasswordService {

    private static final int PASSWORD_MAX_BYTES = 64;

    private final UserRepository userRepository;
    private final com.biolog.biologserver.auth.common.service.TokenSessionStore sessions;
    private final PasswordEncoder passwordEncoder;

    public UserPasswordService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            com.biolog.biologserver.auth.common.service.TokenSessionStore sessions
    ) {
        this.userRepository = userRepository;
        this.sessions = sessions;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public void changePassword(
            Integer userId,
            String currentPassword,
            String newPassword
    ) {
        User user = userRepository.findByIdAndDeletedAtIsNull(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "사용자를 찾을 수 없습니다."
                ));

        if (user.getEmail() == null || user.getPassword() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "이메일 회원만 비밀번호를 변경할 수 있습니다."
            );
        }
        if (!isPasswordWithinLimit(currentPassword)
                || !passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "현재 비밀번호가 올바르지 않습니다."
            );
        }
        if (!isPasswordWithinLimit(newPassword)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "비밀번호는 UTF-8 기준 64바이트 이하로 입력해주세요."
            );
        }
        if (passwordEncoder.matches(newPassword, user.getPassword())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "새 비밀번호는 현재 비밀번호와 다르게 입력해주세요."
            );
        }

        user.changePassword(passwordEncoder.encode(newPassword));
        userRepository.saveAndFlush(user);
        sessions.revokeAll("USER", user.getId().toString());
    }

    private boolean isPasswordWithinLimit(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length <= PASSWORD_MAX_BYTES;
    }
}
