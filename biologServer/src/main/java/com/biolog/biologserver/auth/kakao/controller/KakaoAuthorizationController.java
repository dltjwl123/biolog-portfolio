package com.biolog.biologserver.auth.kakao.controller;

import com.biolog.biologserver.auth.common.dto.AuthResponse;
import com.biolog.biologserver.auth.kakao.client.KakaoOAuthClient;
import com.biolog.biologserver.auth.kakao.client.KakaoProfileClient;
import com.biolog.biologserver.auth.kakao.config.KakaoAuthProperties;
import com.biolog.biologserver.auth.kakao.domain.KakaoIdentity;
import com.biolog.biologserver.auth.kakao.dto.CompleteKakaoRegistrationRequest;
import com.biolog.biologserver.auth.kakao.dto.KakaoLoginResponse;
import com.biolog.biologserver.auth.kakao.dto.KakaoTicketExchangeRequest;
import com.biolog.biologserver.auth.kakao.service.KakaoAuthService;
import com.biolog.biologserver.auth.kakao.service.KakaoLoginTicketService;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;

@RestController
@RequestMapping("/api/auth/kakao")
public class KakaoAuthorizationController {

    static final String STATE_COOKIE_NAME = "biolog_kakao_oauth_state";
    private static final int STATE_BYTE_LENGTH = 32;
    private static final Duration STATE_COOKIE_MAX_AGE = Duration.ofMinutes(5);

    private final KakaoAuthProperties properties;
    private final KakaoOAuthClient kakaoOAuthClient;
    private final KakaoProfileClient kakaoProfileClient;
    private final KakaoLoginTicketService kakaoLoginTicketService;
    private final KakaoAuthService kakaoAuthService;
    private final SecureRandom secureRandom;

    public KakaoAuthorizationController(
            KakaoAuthProperties properties,
            KakaoOAuthClient kakaoOAuthClient,
            KakaoProfileClient kakaoProfileClient,
            KakaoLoginTicketService kakaoLoginTicketService,
            KakaoAuthService kakaoAuthService
    ) {
        this.properties = properties;
        this.kakaoOAuthClient = kakaoOAuthClient;
        this.kakaoProfileClient = kakaoProfileClient;
        this.kakaoLoginTicketService = kakaoLoginTicketService;
        this.kakaoAuthService = kakaoAuthService;
        this.secureRandom = new SecureRandom();
    }

    @GetMapping("/start")
    public ResponseEntity<Void> start() {
        if (!properties.isConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "카카오 로그인이 설정되지 않았습니다.");
        }

        URI redirectUri = parseRedirectUri();
        parseAppRedirectUri();
        String state = createState();
        URI authorizationUri = UriComponentsBuilder
                .fromUriString(properties.authorizationUrl())
                .queryParam("response_type", "code")
                .queryParam("client_id", properties.restApiKey())
                .queryParam("redirect_uri", properties.redirectUri())
                .queryParam("state", state)
                .build()
                .encode()
                .toUri();
        ResponseCookie stateCookie = ResponseCookie
                .from(STATE_COOKIE_NAME, state)
                .httpOnly(true)
                .secure("https".equalsIgnoreCase(redirectUri.getScheme()))
                .sameSite("Lax")
                .path("/api/auth/kakao")
                .maxAge(STATE_COOKIE_MAX_AGE)
                .build();

        return ResponseEntity
                .status(HttpStatus.FOUND)
                .location(authorizationUri)
                .header(HttpHeaders.SET_COOKIE, stateCookie.toString())
                .build();
    }

    @GetMapping("/callback")
    public ResponseEntity<Void> callback(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String error,
            @CookieValue(name = STATE_COOKIE_NAME, required = false) String expectedState,
            HttpServletResponse servletResponse
    ) {
        URI redirectUri = parseRedirectUri();
        URI appRedirectUri = parseAppRedirectUri();
        servletResponse.addHeader(HttpHeaders.SET_COOKIE, expiredStateCookie(redirectUri).toString());

        if (!matchesState(expectedState, state)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "카카오 로그인 요청을 확인할 수 없습니다.");
        }
        if (error != null && !error.isBlank()) {
            return redirectToApp(appRedirectUri, "error", "authorization_failed");
        }
        if (code == null || code.isBlank()) {
            return redirectToApp(appRedirectUri, "error", "invalid_callback");
        }

        String accessToken = kakaoOAuthClient.exchangeAuthorizationCode(code);
        KakaoIdentity identity = kakaoProfileClient.verify(accessToken);
        String ticket = kakaoLoginTicketService.issue(identity);
        return redirectToApp(appRedirectUri, "ticket", ticket);
    }

    @PostMapping("/exchange")
    public KakaoLoginResponse exchange(@Valid @RequestBody KakaoTicketExchangeRequest request) {
        KakaoIdentity identity = kakaoLoginTicketService.consume(request.ticket());
        return kakaoAuthService.login(identity);
    }

    @PostMapping("/complete-registration")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse completeRegistration(
            @Valid @RequestBody CompleteKakaoRegistrationRequest request
    ) {
        return kakaoAuthService.completeRegistration(
                request.registrationToken(),
                request.nickname(),
                request.description(),
                request.recoveryEmail(),
                request.acceptedTermIds()
        );
    }

    private URI parseRedirectUri() {
        try {
            URI redirectUri = URI.create(properties.redirectUri());
            String scheme = redirectUri.getScheme();
            if ((!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))
                    || redirectUri.getHost() == null
                    || redirectUri.getRawQuery() != null
                    || redirectUri.getRawFragment() != null) {
                throw new IllegalArgumentException("Invalid Kakao Redirect URI");
            }
            return redirectUri;
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "카카오 Redirect URI 설정이 올바르지 않습니다.",
                    exception
            );
        }
    }

    private URI parseAppRedirectUri() {
        try {
            URI appRedirectUri = URI.create(properties.appRedirectUri());
            if (appRedirectUri.getScheme() == null
                    || appRedirectUri.getHost() == null
                    || appRedirectUri.getRawQuery() != null
                    || appRedirectUri.getRawFragment() != null) {
                throw new IllegalArgumentException("Invalid app Redirect URI");
            }
            return appRedirectUri;
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "앱 Redirect URI 설정이 올바르지 않습니다.",
                    exception
            );
        }
    }

    private ResponseCookie expiredStateCookie(URI redirectUri) {
        return ResponseCookie
                .from(STATE_COOKIE_NAME, "")
                .httpOnly(true)
                .secure("https".equalsIgnoreCase(redirectUri.getScheme()))
                .sameSite("Lax")
                .path("/api/auth/kakao")
                .maxAge(Duration.ZERO)
                .build();
    }

    private boolean matchesState(String expectedState, String actualState) {
        return expectedState != null
                && actualState != null
                && MessageDigest.isEqual(
                        expectedState.getBytes(StandardCharsets.UTF_8),
                        actualState.getBytes(StandardCharsets.UTF_8)
                );
    }

    private ResponseEntity<Void> redirectToApp(URI appRedirectUri, String parameter, String value) {
        URI location = UriComponentsBuilder
                .fromUri(appRedirectUri)
                .queryParam(parameter, value)
                .build()
                .encode()
                .toUri();
        return ResponseEntity.status(HttpStatus.FOUND).location(location).build();
    }

    private String createState() {
        byte[] bytes = new byte[STATE_BYTE_LENGTH];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
