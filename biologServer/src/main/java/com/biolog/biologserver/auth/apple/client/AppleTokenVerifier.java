package com.biolog.biologserver.auth.apple.client;

import com.biolog.biologserver.auth.apple.domain.AppleIdentity;

public interface AppleTokenVerifier {

    AppleIdentity verify(String idToken, String nonce);
}
