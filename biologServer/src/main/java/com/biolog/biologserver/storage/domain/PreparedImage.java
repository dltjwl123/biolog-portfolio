package com.biolog.biologserver.storage.domain;

public record PreparedImage(
        int imageIndex,
        String pendingKey,
        int width,
        int height,
        long originalSize,
        long optimizedSize
) {
}
