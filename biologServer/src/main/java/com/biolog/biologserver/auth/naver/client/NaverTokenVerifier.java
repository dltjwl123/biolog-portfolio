package com.biolog.biologserver.auth.naver.client;

import com.biolog.biologserver.auth.naver.domain.NaverIdentity;

public interface NaverTokenVerifier {

    NaverIdentity verify(String accessToken);
}
