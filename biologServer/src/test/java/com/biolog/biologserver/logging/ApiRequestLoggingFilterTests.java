package com.biolog.biologserver.logging;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerMapping;
import org.slf4j.MDC;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(OutputCaptureExtension.class)
class ApiRequestLoggingFilterTests {

    private final ApiRequestLoggingFilter filter = new ApiRequestLoggingFilter();

    @Test
    void rejectsMissingOrInvalidRequestIdInsteadOfGeneratingAnotherId() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/test");
        assertThatThrownBy(() -> ApiRequestLoggingFilter.requestId(request))
                .isInstanceOf(IllegalStateException.class);
        request.setAttribute(ApiRequestLoggingFilter.REQUEST_ID_ATTRIBUTE, " ");
        assertThatThrownBy(() -> ApiRequestLoggingFilter.requestId(request))
                .isInstanceOf(IllegalStateException.class);
        request.setAttribute(ApiRequestLoggingFilter.REQUEST_ID_ATTRIBUTE, 123);
        assertThatThrownBy(() -> ApiRequestLoggingFilter.requestId(request))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void classifiesAuthorizationWithoutLoggingItsValue() {
        assertThat(ApiRequestLoggingFilter.authenticationType(null)).isEqualTo("guest");
        assertThat(ApiRequestLoggingFilter.authenticationType("Bearer token-value"))
                .isEqualTo("bearer");
        assertThat(ApiRequestLoggingFilter.authenticationType(" ")).isEqualTo("invalid");
        assertThat(ApiRequestLoggingFilter.authenticationType("Basic value")).isEqualTo("invalid");
    }

    @Test
    void logsMatchedRouteWithoutQueryValues(CapturedOutput output) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(
                "GET",
                "/api/observations/map"
        );
        request.setQueryString("south=37.5&query=private-search");
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer token-value");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (servletRequest, servletResponse) -> {
            servletRequest.setAttribute(
                    HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE,
                    "/api/observations/map"
            );
            ((MockHttpServletResponse) servletResponse).setStatus(200);
        });

        assertThat(output).contains("api_request");
        assertThat(output).contains("route=/api/observations/map");
        assertThat(output).contains("authType=bearer");
        assertThat(output).contains("status=200");
        assertThat(output).doesNotContain("private-search");
        assertThat(output).doesNotContain("37.5");
        assertThat(output).doesNotContain("token-value");
    }

    @Test
    void reportsUnhandledFailureAsServerError(CapturedOutput output) {
        MockHttpServletRequest request = new MockHttpServletRequest(
                "GET",
                "/api/observations/map"
        );
        MockHttpServletResponse response = new MockHttpServletResponse();

        MDC.put("requestId", "stale-request-id");
        assertThatThrownBy(() -> filter.doFilter(
                request,
                response,
                (servletRequest, servletResponse) -> {
                    servletRequest.setAttribute(
                            HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE,
                            "/api/observations/map"
                    );
                    throw new ServletException("failed");
                }
        )).isInstanceOf(ServletException.class);

        assertThat(output).contains("route=/api/observations/map");
        assertThat(output).contains("status=500");
        assertThat(output).contains("jakarta.servlet.ServletException");
        assertThat(output).doesNotContain("ServletException: failed");
        assertThat(MDC.get("requestId")).isNull();
        assertThat(response.getHeader("X-Request-ID")).isNotBlank();
        assertThat(response.getHeader("X-Request-ID")).isNotEqualTo("stale-request-id");
    }

    @Test
    void skipsSuccessfulHealthCheck(CapturedOutput output) throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest(
                "GET",
                "/api/health-check"
        );
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (servletRequest, servletResponse) ->
                servletRequest.setAttribute(
                        HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE,
                        "/api/health-check"
                )
        );

        assertThat(output).doesNotContain("api_request");
    }
}
