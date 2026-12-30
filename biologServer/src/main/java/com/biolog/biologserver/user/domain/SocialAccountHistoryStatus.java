package com.biolog.biologserver.user.domain;

public enum SocialAccountHistoryStatus {
    CONNECTED("connected"),
    DEACTIVATED("deactivated");

    private final String value;

    SocialAccountHistoryStatus(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }
}
