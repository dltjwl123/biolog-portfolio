package com.biolog.biologserver.challenge.domain;

import java.time.Instant;

public interface ChallengeActivity {
    String type();
    Integer userId();
    String creditKey();
    Instant occurredAt();
}
