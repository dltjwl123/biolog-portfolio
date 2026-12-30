package com.biolog.biologserver.auth.kakao.client;

import com.biolog.biologserver.auth.kakao.domain.KakaoIdentity;
import com.biolog.biologserver.auth.kakao.dto.KakaoProfileResponse;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class KakaoProfileClient {

    private final RestClient restClient;

    public KakaoProfileClient(@Qualifier("kakaoApiRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    public KakaoIdentity verify(String accessToken) {
        try {
            KakaoProfileResponse profile = restClient.get()
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .onStatus(status -> status.value() == 401 || status.value() == 403,
                            (request, upstreamResponse) -> {
                                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "유효하지 않은 카카오 토큰입니다.");
                            })
                    .onStatus(status -> status.is4xxClientError() || status.is5xxServerError(),
                            (request, upstreamResponse) -> {
                                throw new ResponseStatusException(
                                        HttpStatus.SERVICE_UNAVAILABLE,
                                        "카카오 사용자 정보를 확인할 수 없습니다."
                                );
                            })
                    .body(KakaoProfileResponse.class);

            if (profile == null || profile.id() <= 0) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "카카오 사용자 정보를 확인할 수 없습니다.");
            }
            return new KakaoIdentity(Long.toString(profile.id()));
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
