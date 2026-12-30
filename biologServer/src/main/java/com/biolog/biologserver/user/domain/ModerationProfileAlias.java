package com.biolog.biologserver.user.domain;

import java.security.SecureRandom;
import java.util.regex.Pattern;

public final class ModerationProfileAlias {
    private static final String PREFIX = "관찰자";
    private static final char[] ALPHABET =
            "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final int SUFFIX_LENGTH = 10;
    private static final Pattern RESERVED_PATTERN = Pattern.compile(
            "^" + PREFIX + "[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{" + SUFFIX_LENGTH + "}$"
    );
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private ModerationProfileAlias() {
    }

    public static String createCandidate() {
        StringBuilder alias = new StringBuilder(PREFIX);
        for (int index = 0; index < SUFFIX_LENGTH; index++) {
            alias.append(ALPHABET[SECURE_RANDOM.nextInt(ALPHABET.length)]);
        }
        return alias.toString();
    }

    public static boolean isReserved(String nickname) {
        return nickname != null && RESERVED_PATTERN.matcher(nickname).matches();
    }
}
