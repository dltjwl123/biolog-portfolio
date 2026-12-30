package com.biolog.biologserver.auth.common.domain;

import java.time.Instant;
import java.util.UUID;

public record AuthSession(UUID id, String kind, String subject, int version, Instant expiresAt) {}
