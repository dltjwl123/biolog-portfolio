package com.biolog.biologserver.moderation.domain;

public enum ModerationTargetType {
    OBSERVATION,
    IDENTIFICATION_OPINION,
    PROFILE_NICKNAME,
    PROFILE_PHOTO;

    public boolean isProfileTarget() {
        return this == PROFILE_NICKNAME || this == PROFILE_PHOTO;
    }

    public boolean isContentTarget() {
        return !isProfileTarget();
    }
}
