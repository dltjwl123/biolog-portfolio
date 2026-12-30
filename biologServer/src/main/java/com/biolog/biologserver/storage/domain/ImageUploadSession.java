package com.biolog.biologserver.storage.domain;

public record ImageUploadSession(
        String status,
        String manifest,
        String fingerprint,
        String response
) {
}
