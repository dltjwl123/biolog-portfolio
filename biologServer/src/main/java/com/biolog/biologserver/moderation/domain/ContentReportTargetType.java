package com.biolog.biologserver.moderation.domain;

public enum ContentReportTargetType {
    OBSERVATION(ModerationTargetType.OBSERVATION),
    IDENTIFICATION_OPINION(ModerationTargetType.IDENTIFICATION_OPINION);

    private final ModerationTargetType moderationTargetType;

    ContentReportTargetType(ModerationTargetType moderationTargetType) {
        this.moderationTargetType = moderationTargetType;
    }

    public ModerationTargetType toModerationTargetType() {
        return moderationTargetType;
    }
}
