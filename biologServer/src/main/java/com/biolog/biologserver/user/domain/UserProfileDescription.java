package com.biolog.biologserver.user.domain;

import org.springframework.http.HttpStatus;

import org.springframework.web.server.ResponseStatusException;

public final class UserProfileDescription {
    public static final int MAX_CODE_POINT_LENGTH = 500;

    private UserProfileDescription() {
    }

    public static String normalize(String description) {
        String normalized = description == null ? "" : description;
        if (normalized.codePointCount(0, normalized.length()) > MAX_CODE_POINT_LENGTH) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "소개는 500자 이하로 입력해주세요."
            );
        }
        return normalized;
    }
}
