package com.biolog.biologserver.user.domain;

public enum SocialProvider {
    GOOGLE(1),
    APPLE(2),
    KAKAO(3),
    NAVER(4);

    private final int value;

    SocialProvider(int value) {
        this.value = value;
    }

    public int getValue() {
        return value;
    }
}
