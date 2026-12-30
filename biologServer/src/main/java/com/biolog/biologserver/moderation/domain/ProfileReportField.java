package com.biolog.biologserver.moderation.domain;

public enum ProfileReportField {
    NICKNAME(ModerationTargetType.PROFILE_NICKNAME),
    PHOTO(ModerationTargetType.PROFILE_PHOTO);

    private final ModerationTargetType moderationTargetType;

    ProfileReportField(ModerationTargetType moderationTargetType) {
        this.moderationTargetType = moderationTargetType;
    }

    public ModerationTargetType toModerationTargetType() {
        return moderationTargetType;
    }
}
