package com.biolog.biologserver.auth.kakao.controller;

import com.biolog.biologserver.auth.common.dto.AuthResponse;
import com.biolog.biologserver.auth.common.dto.UserResponse;
import com.biolog.biologserver.auth.kakao.client.KakaoOAuthClient;
import com.biolog.biologserver.auth.kakao.client.KakaoProfileClient;
import com.biolog.biologserver.auth.kakao.config.KakaoAuthProperties;
import com.biolog.biologserver.auth.kakao.domain.KakaoIdentity;
import com.biolog.biologserver.auth.kakao.dto.CompleteKakaoRegistrationRequest;
import com.biolog.biologserver.auth.kakao.dto.KakaoLoginResponse;
import com.biolog.biologserver.auth.kakao.dto.KakaoTicketExchangeRequest;
import com.biolog.biologserver.auth.kakao.service.KakaoAuthService;
import com.biolog.biologserver.auth.kakao.service.KakaoLoginTicketService;
import com.biolog.biologserver.user.domain.User;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.util.MultiValueMap;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class KakaoAuthorizationControllerTests {
    private static final List<Long> ACCEPTED_TERM_IDS = List.of(101L, 202L);

    @Test
    void redirectsToKakaoWithStateCookie() {
        KakaoAuthorizationController controller = controllerWithMocks();

        ResponseEntity<Void> response = controller.start();
        MultiValueMap<String, String> queryParameters = UriComponentsBuilder
                .fromUri(response.getHeaders().getLocation())
                .build()
                .getQueryParams();
        String state = queryParameters.getFirst("state");
        String cookie = response.getHeaders().getFirst(HttpHeaders.SET_COOKIE);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FOUND);
        assertThat(response.getHeaders().getLocation().getHost()).isEqualTo("kauth.kakao.com");
        assertThat(queryParameters.getFirst("response_type")).isEqualTo("code");
        assertThat(queryParameters.getFirst("client_id")).isEqualTo("test-rest-api-key");
        assertThat(queryParameters.getFirst("redirect_uri"))
                .isEqualTo("https://api.example.com/api/auth/kakao/callback");
        assertThat(state).matches("[A-Za-z0-9_-]{43}");
        assertThat(response.getHeaders().getLocation().toString()).doesNotContain("test-client-secret");
        assertThat(cookie)
                .contains(KakaoAuthorizationController.STATE_COOKIE_NAME + "=" + state)
                .contains("Path=/api/auth/kakao")
                .contains("Max-Age=300")
                .contains("Secure")
                .contains("HttpOnly")
                .contains("SameSite=Lax");
    }

    @Test
    void rejectsMissingConfiguration() {
        KakaoAuthProperties properties = new KakaoAuthProperties(
                "https://kauth.kakao.com/oauth/authorize",
                "https://kauth.kakao.com/oauth/token",
                "https://kapi.kakao.com/v2/user/me",
                "",
                "",
                "",
                "",
                600,
                60
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> controller(properties, mock(KakaoOAuthClient.class), mock(KakaoProfileClient.class),
                        mock(KakaoLoginTicketService.class), mock(KakaoAuthService.class)).start()
        );

        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void rejectsRedirectUriWithQueryParameters() {
        KakaoAuthProperties properties = new KakaoAuthProperties(
                "https://kauth.kakao.com/oauth/authorize",
                "https://kauth.kakao.com/oauth/token",
                "https://kapi.kakao.com/v2/user/me",
                "test-rest-api-key",
                "test-client-secret",
                "https://api.example.com/api/auth/kakao/callback?environment=test",
                "biologdemo://auth/kakao",
                600,
                60
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> controller(properties, mock(KakaoOAuthClient.class), mock(KakaoProfileClient.class),
                        mock(KakaoLoginTicketService.class), mock(KakaoAuthService.class)).start()
        );

        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void callbackValidatesStateAndRedirectsWithOneTimeTicket() {
        KakaoOAuthClient oAuthClient = mock(KakaoOAuthClient.class);
        KakaoProfileClient profileClient = mock(KakaoProfileClient.class);
        KakaoLoginTicketService ticketService = mock(KakaoLoginTicketService.class);
        KakaoAuthorizationController controller = controller(
                configuredProperties(),
                oAuthClient,
                profileClient,
                ticketService,
                mock(KakaoAuthService.class)
        );
        KakaoIdentity identity = new KakaoIdentity("12345");
        when(oAuthClient.exchangeAuthorizationCode("authorization-code")).thenReturn("kakao-access-token");
        when(profileClient.verify("kakao-access-token")).thenReturn(identity);
        when(ticketService.issue(identity)).thenReturn("one-time-ticket");
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();

        ResponseEntity<Void> response = controller.callback(
                "authorization-code",
                "expected-state",
                null,
                "expected-state",
                servletResponse
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FOUND);
        assertThat(response.getHeaders().getLocation().toString())
                .isEqualTo("biologdemo://auth/kakao?ticket=one-time-ticket")
                .doesNotContain("kakao-access-token");
        assertThat(servletResponse.getHeader(HttpHeaders.SET_COOKIE))
                .contains(KakaoAuthorizationController.STATE_COOKIE_NAME + "=")
                .contains("Max-Age=0")
                .contains("HttpOnly");
        verify(ticketService).issue(identity);
    }

    @Test
    void callbackRejectsMismatchedStateAndClearsCookie() {
        KakaoOAuthClient oAuthClient = mock(KakaoOAuthClient.class);
        KakaoProfileClient profileClient = mock(KakaoProfileClient.class);
        KakaoLoginTicketService ticketService = mock(KakaoLoginTicketService.class);
        KakaoAuthorizationController controller = controller(
                configuredProperties(),
                oAuthClient,
                profileClient,
                ticketService,
                mock(KakaoAuthService.class)
        );
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> controller.callback(
                        "authorization-code",
                        "attacker-state",
                        null,
                        "expected-state",
                        servletResponse
                )
        );

        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(servletResponse.getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");
        verifyNoInteractions(oAuthClient, profileClient, ticketService);
    }

    @Test
    void callbackMapsKakaoCancellationToSafeAppError() {
        KakaoOAuthClient oAuthClient = mock(KakaoOAuthClient.class);
        KakaoProfileClient profileClient = mock(KakaoProfileClient.class);
        KakaoLoginTicketService ticketService = mock(KakaoLoginTicketService.class);
        KakaoAuthorizationController controller = controller(
                configuredProperties(),
                oAuthClient,
                profileClient,
                ticketService,
                mock(KakaoAuthService.class)
        );

        ResponseEntity<Void> response = controller.callback(
                null,
                "expected-state",
                "access_denied",
                "expected-state",
                new MockHttpServletResponse()
        );

        assertThat(response.getHeaders().getLocation().toString())
                .isEqualTo("biologdemo://auth/kakao?error=authorization_failed");
        verifyNoInteractions(oAuthClient, profileClient, ticketService);
    }

    @Test
    void exchangesTicketAndCompletesRegistrationThroughExistingUserFlow() {
        KakaoLoginTicketService ticketService = mock(KakaoLoginTicketService.class);
        KakaoAuthService authService = mock(KakaoAuthService.class);
        KakaoAuthorizationController controller = controller(
                configuredProperties(),
                mock(KakaoOAuthClient.class),
                mock(KakaoProfileClient.class),
                ticketService,
                authService
        );
        KakaoIdentity identity = new KakaoIdentity("12345");
        KakaoLoginResponse loginResponse = KakaoLoginResponse.registrationRequired("registration-token");
        AuthResponse authResponse = new AuthResponse(
                "access-token",
                "Bearer",
                new UserResponse(
                        1,
                        null,
                        "kakao-user",
                        "",
                        null,
                        "2026-08-31",
                        false
                ),
                "refresh-token", 900, java.time.Instant.now().plusSeconds(30 * 86400L)
        );
        when(ticketService.consume("one-time-ticket")).thenReturn(identity);
        when(authService.login(identity)).thenReturn(loginResponse);
        when(authService.completeRegistration(
                "registration-token",
                "kakao-user",
                "",
                "kakao@example.com",
                ACCEPTED_TERM_IDS
        ))
                .thenReturn(authResponse);

        assertThat(controller.exchange(new KakaoTicketExchangeRequest("one-time-ticket")))
                .isEqualTo(loginResponse);
        assertThat(controller.completeRegistration(
                new CompleteKakaoRegistrationRequest(
                        "registration-token",
                        "kakao-user",
                        "",
                        "kakao@example.com",
                        ACCEPTED_TERM_IDS
                )
        )).isEqualTo(authResponse);
    }

    private KakaoAuthProperties configuredProperties() {
        return new KakaoAuthProperties(
                "https://kauth.kakao.com/oauth/authorize",
                "https://kauth.kakao.com/oauth/token",
                "https://kapi.kakao.com/v2/user/me",
                "test-rest-api-key",
                "test-client-secret",
                "https://api.example.com/api/auth/kakao/callback",
                "biologdemo://auth/kakao",
                600,
                60
        );
    }

    private KakaoAuthorizationController controllerWithMocks() {
        return controller(
                configuredProperties(),
                mock(KakaoOAuthClient.class),
                mock(KakaoProfileClient.class),
                mock(KakaoLoginTicketService.class),
                mock(KakaoAuthService.class)
        );
    }

    private KakaoAuthorizationController controller(
            KakaoAuthProperties properties,
            KakaoOAuthClient oAuthClient,
            KakaoProfileClient profileClient,
            KakaoLoginTicketService ticketService,
            KakaoAuthService authService
    ) {
        return new KakaoAuthorizationController(
                properties,
                oAuthClient,
                profileClient,
                ticketService,
                authService
        );
    }
}
