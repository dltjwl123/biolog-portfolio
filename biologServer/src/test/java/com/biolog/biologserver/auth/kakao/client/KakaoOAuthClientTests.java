package com.biolog.biologserver.auth.kakao.client;

import com.biolog.biologserver.auth.kakao.config.KakaoAuthProperties;
import com.biolog.biologserver.user.domain.User;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KakaoOAuthClientTests {

    private static final String AUTHORIZATION_CODE = "test-authorization-code";
    private static final String CLIENT_SECRET = "test-client-secret";

    private MockRestServiceServer server;
    private KakaoOAuthClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://kauth.kakao.com/oauth/token");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new KakaoOAuthClient(builder.build(), configuredProperties());
    }

    @Test
    void exchangesAuthorizationCodeForAccessToken() {
        server.expect(requestTo("https://kauth.kakao.com/oauth/token"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(content().string(allOf(
                        containsString("grant_type=authorization_code"),
                        containsString("client_id=test-rest-api-key"),
                        containsString("client_secret=" + CLIENT_SECRET),
                        containsString("redirect_uri=https%3A%2F%2Fapi.example.com%2Fapi%2Fauth%2Fkakao%2Fcallback"),
                        containsString("code=" + AUTHORIZATION_CODE)
                )))
                .andRespond(withSuccess("{\"access_token\":\"test-access-token\"}", MediaType.APPLICATION_JSON));

        String accessToken = client.exchangeAuthorizationCode(AUTHORIZATION_CODE);

        assertThat(accessToken).isEqualTo("test-access-token");
        server.verify();
    }

    @Test
    void mapsKakaoErrorWithoutExposingSecrets() {
        server.expect(requestTo("https://kauth.kakao.com/oauth/token"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":\"invalid_grant\",\"secret\":\"upstream-secret\"}"));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> client.exchangeAuthorizationCode(AUTHORIZATION_CODE)
        );

        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(exception.getMessage())
                .doesNotContain(AUTHORIZATION_CODE, CLIENT_SECRET, "upstream-secret");
        server.verify();
    }

    private KakaoAuthProperties configuredProperties() {
        return new KakaoAuthProperties(
                "https://kauth.kakao.com/oauth/authorize",
                "https://kauth.kakao.com/oauth/token",
                "https://kapi.kakao.com/v2/user/me",
                "test-rest-api-key",
                CLIENT_SECRET,
                "https://api.example.com/api/auth/kakao/callback",
                "biologdemo://auth/kakao",
                600,
                60
        );
    }
}
