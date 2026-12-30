package com.biolog.biologserver.challenge.dto;

import java.util.List;

public record ChallengeUpdates(List<UnlockedChallengeResponse> newlyUnlocked) {
    private static final ChallengeUpdates EMPTY = new ChallengeUpdates(List.of());

    public ChallengeUpdates {
        newlyUnlocked = List.copyOf(newlyUnlocked);
    }

    public static ChallengeUpdates empty() {
        return EMPTY;
    }
}
