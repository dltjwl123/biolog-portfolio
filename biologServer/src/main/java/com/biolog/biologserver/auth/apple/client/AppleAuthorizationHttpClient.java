package com.biolog.biologserver.auth.apple.client;

import com.biolog.biologserver.auth.apple.config.AppleAuthProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class AppleAuthorizationHttpClient implements AppleAuthorizationClient {
    private final AppleAuthProperties properties;
    private final AppleClientSecret secret;
    private final ObjectMapper mapper;
    private final HttpClient http;

    @org.springframework.beans.factory.annotation.Autowired
    public AppleAuthorizationHttpClient(AppleAuthProperties properties, AppleClientSecret secret,
                                        ObjectMapper mapper) {
        this(properties, secret, mapper, HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10)).build());
    }

    AppleAuthorizationHttpClient(AppleAuthProperties properties, AppleClientSecret secret,
                                 ObjectMapper mapper, HttpClient http) {
        this.properties = properties;
        this.secret = secret;
        this.mapper = mapper;
        this.http = http;
    }

    @Override
    public Tokens exchange(String authorizationCode) {
        if (authorizationCode == null || authorizationCode.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Apple 인증 코드가 필요합니다.");
        }
        HttpResponse<String> response = post("token", Map.of(
                "grant_type", "authorization_code", "code", authorizationCode));
        if (response.statusCode() == 400) {
            try {
                JsonNode error = mapper.readTree(response.body());
                if (error != null && "invalid_grant".equals(error.path("error").asText())) {
                    throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                            "Apple 인증 코드가 유효하지 않습니다. 다시 로그인해주세요.");
                }
            } catch (IOException exception) {
                throw unavailable();
            }
            throw unavailable();
        }
        requireSuccess(response);
        try {
            JsonNode body = mapper.readTree(response.body());
            String idToken = body.path("id_token").asText();
            String refreshToken = body.path("refresh_token").asText();
            if (!body.path("id_token").isTextual() || !body.path("refresh_token").isTextual()
                    || idToken.isBlank() || refreshToken.isBlank()) {
                throw unavailable();
            }
            return new Tokens(idToken, refreshToken);
        } catch (IOException | NullPointerException exception) {
            throw unavailable();
        }
    }

    @Override
    public void revoke(String refreshToken) {
        requireSuccess(post("revoke", Map.of("token", refreshToken, "token_type_hint", "refresh_token")));
    }

    private HttpResponse<String> post(String endpoint, Map<String, String> fields) {
        Map<String, String> form = new LinkedHashMap<>(fields);
        form.put("client_id", properties.bundleId());
        form.put("client_secret", secret.create());
        String encoded = form.entrySet().stream().map(entry -> encode(entry.getKey()) + "="
                + encode(entry.getValue())).collect(Collectors.joining("&"));
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://appleid.apple.com/auth/" + endpoint))
                .timeout(Duration.ofSeconds(10)).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(encoded)).build();
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (IOException exception) {
            throw unavailable();
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static void requireSuccess(HttpResponse<String> response) {
        if (response.statusCode() != 200) {
            throw unavailable();
        }
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Apple 인증 서버에 연결하지 못했습니다. 잠시 후 다시 시도해주세요.");
    }
}
