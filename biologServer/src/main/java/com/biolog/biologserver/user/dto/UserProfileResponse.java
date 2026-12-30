package com.biolog.biologserver.user.dto;

import com.biolog.biologserver.user.domain.User;

public record UserProfileResponse(
        Integer id,
        String nickname,
        String description,
        String profilePhotoUrl,
        String joinedAt,
        boolean isActivityInvisible,
        boolean isDeleted
) {
    public static UserProfileResponse from(User user, String profilePhotoUrl) {
        return new UserProfileResponse(
                user.getId(),
                user.getPublicNickname(),
                user.getPublicDescription(),
                profilePhotoUrl,
                user.getCreatedAt().toLocalDate().toString(),
                user.isActivityInvisible(),
                user.getDeletedAt() != null
        );
    }
}
