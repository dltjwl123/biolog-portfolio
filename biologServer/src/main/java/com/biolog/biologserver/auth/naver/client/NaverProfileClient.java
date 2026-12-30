package com.biolog.biologserver.auth.naver.client;

import com.biolog.biologserver.auth.naver.domain.NaverIdentity;
import com.biolog.biologserver.auth.naver.dto.NaverProfileResponse;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class NaverProfileClient implements NaverTokenVerifier {

    private final RestClient restClient;

    public NaverProfileClient(@Qualifier("naverRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    @Override
    public NaverIdentity verify(String accessToken) {
        try {
            NaverProfileResponse profile = restClient.get()
                    .uri("/v1/nid/me")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .onStatus(status -> status.value() == 401 || status.value() == 403,
                            (request, response) -> {
                                throw new ResponseStatusException(
                                        HttpStatus.UNAUTHORIZED,
                                        "유효하지 않은 네이버 토큰입니다."
                                );
                            })
                    .onStatus(status -> status.is4xxClientError() || status.is5xxServerError(),
                            (request, response) -> {
                                throw new ResponseStatusException(
                                        HttpStatus.SERVICE_UNAVAILABLE,
                                        "네이버 사용자 정보를 확인할 수 없습니다."
                                );
                            })
                    .body(NaverProfileResponse.class);

            if (profile == null
                    || !"00".equals(profile.resultcode())
                    || profile.response() == null
                    || profile.response().id() == null
                    || profile.response().id().isBlank()) {
                throw new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "네이버 사용자 정보를 확인할 수 없습니다."
                );
            }
            return new NaverIdentity(profile.response().id());
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (RestClientException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "네이버 로그인 서비스에 연결할 수 없습니다.",
                    exception
            );
        }
    }
}
