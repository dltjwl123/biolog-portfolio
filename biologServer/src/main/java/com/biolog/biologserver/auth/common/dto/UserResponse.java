package com.biolog.biologserver.auth.common.dto;

import com.biolog.biologserver.user.domain.User;

public record UserResponse(
        Integer id,
        String email,
        String nickname,
        String description,
        String profilePhotoUrl,
        String joinedAt,
        boolean isActivityInvisible
) {

    public static UserResponse from(User user, String profilePhotoUrl) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getPublicNickname(),
                user.getPublicDescription(),
                profilePhotoUrl,
                user.getCreatedAt().toLocalDate().toString(),
                user.isActivityInvisible()
        );
    }
}
