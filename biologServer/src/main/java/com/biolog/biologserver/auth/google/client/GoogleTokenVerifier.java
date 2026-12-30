package com.biolog.biologserver.auth.google.client;

import com.biolog.biologserver.auth.google.domain.GoogleIdentity;

public interface GoogleTokenVerifier {

    GoogleIdentity verify(String idToken);
}
