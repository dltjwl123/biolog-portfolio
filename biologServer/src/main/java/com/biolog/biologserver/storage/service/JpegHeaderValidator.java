package com.biolog.biologserver.storage.service;

import java.io.IOException;
import java.io.InputStream;

/** Checks a bounded JPEG header, without decoding pixels or allocating segment buffers. */
public final class JpegHeaderValidator {
    public static final int MAX_HEADER_BYTES = 64 * 1024;

    private JpegHeaderValidator() {}

    public record Dimensions(int width, int height) {}

    public static Dimensions inspect(InputStream input) throws IOException {
        Cursor cursor = new Cursor(input);
        if (cursor.read() != 0xff || cursor.read() != 0xd8) {
            throw new IOException("Invalid JPEG signature");
        }
        Dimensions dimensions = null;
        while (true) {
            if (cursor.read() != 0xff) throw new IOException("Invalid JPEG marker");
            int marker;
            do { marker = cursor.read(); } while (marker == 0xff);
            if (marker == 0 || marker == 0xd8 || marker == 0xd9 || marker == 1
                    || marker >= 0xd0 && marker <= 0xd7) throw new IOException("Unexpected marker");
            int length = cursor.word() - 2;
            if (length < 0 || length > MAX_HEADER_BYTES - cursor.count) {
                throw new IOException("Invalid segment length");
            }
            if (marker == 0xc0 || marker == 0xc2) {
                if (dimensions != null || length < 6 || cursor.read() != 8) {
                    throw new IOException("Unsupported JPEG frame");
                }
                int height = cursor.word();
                int width = cursor.word();
                int components = cursor.read();
                if (width == 0 || height == 0 || components != 1 && components != 3
                        || length != 6 + 3 * components) throw new IOException("Invalid JPEG dimensions");
                dimensions = new Dimensions(width, height);
                cursor.discard(length - 6);
            } else if (marker == 0xda) {
                if (dimensions == null || length < 6) throw new IOException("Missing JPEG frame");
                cursor.discard(length);
                return dimensions;
            } else {
                if (marker >= 0xc0 && marker <= 0xcf && marker != 0xc4) {
                    throw new IOException("Unsupported JPEG encoding");
                }
                cursor.discard(length);
            }
        }
    }

    private static final class Cursor {
        private final InputStream input;
        private int count;
        Cursor(InputStream input) { this.input = input; }
        int read() throws IOException {
            if (count >= MAX_HEADER_BYTES) throw new IOException("JPEG header budget exceeded");
            int value = input.read();
            if (value < 0) throw new IOException("Truncated JPEG header");
            count++;
            return value;
        }
        int word() throws IOException { return read() << 8 | read(); }
        void discard(int length) throws IOException { for (int i = 0; i < length; i++) read(); }
    }
}
