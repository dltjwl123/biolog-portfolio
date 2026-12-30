package com.biolog.biologserver.auth.kakao.client;

import com.biolog.biologserver.auth.kakao.config.KakaoAuthProperties;
import com.biolog.biologserver.auth.kakao.dto.KakaoTokenResponse;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class KakaoOAuthClient {

    private final RestClient restClient;
    private final KakaoAuthProperties properties;

    public KakaoOAuthClient(
            @Qualifier("kakaoOAuthRestClient") RestClient restClient,
            KakaoAuthProperties properties
    ) {
        this.restClient = restClient;
        this.properties = properties;
    }

    public String exchangeAuthorizationCode(String authorizationCode) {
        if (!properties.isConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "카카오 로그인이 설정되지 않았습니다.");
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("client_id", properties.restApiKey());
        form.add("client_secret", properties.clientSecret());
        form.add("redirect_uri", properties.redirectUri());
        form.add("code", authorizationCode);

        try {
            KakaoTokenResponse response = restClient.post()
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .onStatus(status -> status.is4xxClientError(), (request, upstreamResponse) -> {
                        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "카카오 인가 코드를 확인할 수 없습니다.");
                    })
                    .onStatus(status -> status.is5xxServerError(), (request, upstreamResponse) -> {
                        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "카카오 토큰을 발급받을 수 없습니다.");
                    })
                    .body(KakaoTokenResponse.class);

            if (response == null || response.accessToken() == null || response.accessToken().isBlank()) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "카카오 토큰 응답이 올바르지 않습니다.");
            }
            return response.accessToken();
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (RestClientException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "카카오 로그인 서비스에 연결할 수 없습니다.",
                    exception
            );
        }
    }
}
