package com.biolog.biologserver.auth.apple.client;

public interface AppleAuthorizationClient {
    Tokens exchange(String authorizationCode);
    void revoke(String refreshToken);

    record Tokens(String idToken, String refreshToken) {
        @Override
        public String toString() {
            return "AppleTokens[redacted]";
        }
    }
}
