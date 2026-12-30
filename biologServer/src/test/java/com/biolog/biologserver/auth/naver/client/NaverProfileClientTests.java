package com.biolog.biologserver.auth.naver.client;

import com.biolog.biologserver.auth.naver.domain.NaverIdentity;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class NaverProfileClientTests {

    private MockRestServiceServer server;
    private NaverProfileClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://openapi.naver.com");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new NaverProfileClient(builder.build());
    }

    @Test
    void verifiesAccessTokenWithNaverProfileApi() {
        server.expect(once(), requestTo("https://openapi.naver.com/v1/nid/me"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer valid-token"))
                .andRespond(withSuccess(
                        """
                                {"resultcode":"00","message":"success","response":{"id":"naver-subject"}}
                                """,
                        MediaType.APPLICATION_JSON
                ));

        NaverIdentity identity = client.verify("valid-token");

        assertEquals("naver-subject", identity.subject());
        server.verify();
    }

    @Test
    void rejectsUnauthorizedAccessToken() {
        server.expect(requestTo("https://openapi.naver.com/v1/nid/me"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> client.verify("invalid-token")
        );

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
        server.verify();
    }

    @Test
    void rejectsProfileWithoutIdentifier() {
        server.expect(requestTo("https://openapi.naver.com/v1/nid/me"))
                .andRespond(withSuccess(
                        """
                                {"resultcode":"00","message":"success","response":{"id":""}}
                                """,
                        MediaType.APPLICATION_JSON
                ));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> client.verify("token-without-subject")
        );

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
        server.verify();
    }
}
