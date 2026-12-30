package com.biolog.biologserver.auth.apple.client;

import com.biolog.biologserver.auth.apple.config.AppleAuthProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Flow;
import java.nio.ByteBuffer;
import java.io.ByteArrayOutputStream;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AppleAuthorizationHttpClientTests {
    @Test
    @SuppressWarnings("unchecked")
    void exchangesCodeAndRevokesWithUrlEncodedFormsWithoutRedirectUri() throws Exception {
        HttpClient http = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn("{\"id_token\":\"synthetic-id\",\"refresh_token\":\"synthetic-refresh\"}");
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);
        AppleClientSecret secret = mock(AppleClientSecret.class);
        when(secret.create()).thenReturn("synthetic-secret");
        var client = new AppleAuthorizationHttpClient(new AppleAuthProperties("org.example.biologdemo", 600),
                secret, new ObjectMapper(), http);
        var tokens = client.exchange("code+with&symbols");
        assertEquals("synthetic-id", tokens.idToken());
        assertEquals("synthetic-refresh", tokens.refreshToken());
        client.revoke(tokens.refreshToken());
        ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http, times(2)).send(captor.capture(), any(HttpResponse.BodyHandler.class));
        var exchange = captor.getAllValues().getFirst();
        assertEquals("https://appleid.apple.com/auth/token", exchange.uri().toString());
        String body = body(exchange);
        assertTrue(body.contains("code=code%2Bwith%26symbols"));
        assertTrue(body.contains("client_id=org.example.biologdemo"));
        assertTrue(body.contains("grant_type=authorization_code"));
        assertFalse(body.contains("redirect_uri"));
        var revoke = captor.getAllValues().getLast();
        assertEquals("https://appleid.apple.com/auth/revoke", revoke.uri().toString());
        assertTrue(body(revoke).contains("token_type_hint=refresh_token"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void appleErrorsDoNotExposeResponseTokens() throws Exception {
        HttpClient http = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(400);
        when(response.body()).thenReturn("{\"error\":\"invalid_grant\",\"detail\":\"sensitive-response-that-must-not-be-exposed\"}");
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);
        AppleClientSecret secret = mock(AppleClientSecret.class);
        when(secret.create()).thenReturn("synthetic-secret");
        var client = new AppleAuthorizationHttpClient(new AppleAuthProperties("org.example.biologdemo", 600),
                secret, new ObjectMapper(), http);
        var error = assertThrows(ResponseStatusException.class, () -> client.exchange("code"));
        assertEquals(401, error.getStatusCode().value());
        assertFalse(error.toString().contains("sensitive-response"));
        assertNull(error.getCause());
        assertEquals(503, assertThrows(ResponseStatusException.class,
                () -> client.revoke("synthetic-refresh")).getStatusCode().value());
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "not-json", "{}", "{\"id_token\":\"id\"}",
            "{\"id_token\":\"id\",\"refresh_token\":\"\"}",
            "{\"id_token\":42,\"refresh_token\":\"refresh\"}"})
    @SuppressWarnings("unchecked")
    void incompleteOrMalformedExchangeResponsesFailSafely(String responseBody) throws Exception {
        HttpClient http = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn(responseBody);
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);
        AppleClientSecret secret = mock(AppleClientSecret.class);
        when(secret.create()).thenReturn("synthetic-secret");
        var client = new AppleAuthorizationHttpClient(new AppleAuthProperties("org.example.biologdemo", 600),
                secret, new ObjectMapper(), http);
        var error = assertThrows(ResponseStatusException.class, () -> client.exchange("code"));
        assertEquals(503, error.getStatusCode().value());
        assertNull(error.getCause());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void blankAuthorizationCodeIsRejectedBeforeCallingApple(String code) {
        HttpClient http = mock(HttpClient.class);
        var client = new AppleAuthorizationHttpClient(new AppleAuthProperties("org.example.biologdemo", 600),
                mock(AppleClientSecret.class), new ObjectMapper(), http);
        var error = assertThrows(ResponseStatusException.class, () -> client.exchange(code));
        assertEquals(400, error.getStatusCode().value());
        verifyNoInteractions(http);
    }

    private static String body(HttpRequest request) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        request.bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<>() {
            public void onSubscribe(Flow.Subscription subscription) { subscription.request(Long.MAX_VALUE); }
            public void onNext(ByteBuffer buffer) {
                byte[] bytes = new byte[buffer.remaining()];
                buffer.get(bytes);
                output.writeBytes(bytes);
            }
            public void onError(Throwable error) { fail(error); }
            public void onComplete() {}
        });
        return output.toString(StandardCharsets.UTF_8);
    }
}
