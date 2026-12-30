package com.biolog.biologserver.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.slf4j.spi.LoggingEventBuilder;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.method.HandlerMethod;

import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.UUID;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ApiRequestLoggingFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(ApiRequestLoggingFilter.class);
    private static final String API_PATH_PREFIX = "/api/";
    private static final String HEALTH_CHECK_ROUTE = "/api/health-check";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final long SLOW_REQUEST_WARNING_MILLIS = 2_000;
    public static final String REQUEST_ID_HEADER = "X-Request-ID";
    public static final String REQUEST_ID_ATTRIBUTE = ApiRequestLoggingFilter.class.getName() + ".requestId";

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(API_PATH_PREFIX);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        long startedAt = System.nanoTime();
        String requestId = UUID.randomUUID().toString();
        request.setAttribute(REQUEST_ID_ATTRIBUTE, requestId);
        response.setHeader(REQUEST_ID_HEADER, requestId);
        MDC.put("requestId", requestId);
        Exception failure = null;

        try {
            filterChain.doFilter(request, response);
        } catch (ServletException | IOException | RuntimeException exception) {
            failure = exception;
            throw exception;
        } finally {
            try {
                int status = failure == null ? response.getStatus() : 500;
                long durationMillis = elapsedMillis(startedAt);
                String route = matchedRoute(request);
                Throwable loggedFailure = failure == null ? ApiErrorLogging.failure(request) : failure;
                if (!isSuccessfulHealthCheck(route, status)) {
                    logRequest(request, route, status, durationMillis, loggedFailure, requestId);
                }
            } finally {
                MDC.remove("requestId");
            }
        }
    }

    public static String requestId(HttpServletRequest request) {
        Object requestId = request.getAttribute(REQUEST_ID_ATTRIBUTE);
        if (requestId instanceof String value && !value.isBlank()) {
            return value;
        }
        throw new IllegalStateException("API request ID has not been initialized by the logging filter.");
    }

    private void logRequest(
            HttpServletRequest request,
            String route,
            int status,
            long durationMillis,
            Throwable failure,
            String requestId
    ) {
        String authenticationType = authenticationType(
                request.getHeader(HttpHeaders.AUTHORIZATION)
        );
        LoggingEventBuilder event = status >= 500 || failure != null ? log.atError()
                : durationMillis >= SLOW_REQUEST_WARNING_MILLIS ? log.atWarn() : log.atInfo();
        event.setCause(failure == null ? null : ApiErrorLogging.safeStackTrace(failure))
                .log("api_request requestId={} method={} route={} handler={} authType={} durationMs={} status={} requestBytes={} exceptionType={}",
                        requestId, request.getMethod(), route, handler(request), authenticationType,
                        durationMillis, status, request.getContentLengthLong(),
                        failure == null ? "none" : failure.getClass().getName());
    }

    private static String handler(HttpServletRequest request) {
        Object handler = request.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE);
        return handler instanceof HandlerMethod method
                ? method.getBeanType().getSimpleName() + "#" + method.getMethod().getName()
                : "unmatched";
    }

    static String authenticationType(String authorization) {
        if (authorization == null) {
            return "guest";
        }
        if (authorization.startsWith(BEARER_PREFIX)
                && authorization.length() > BEARER_PREFIX.length()) {
            return "bearer";
        }
        return "invalid";
    }

    static String matchedRoute(HttpServletRequest request) {
        Object route = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        return route == null ? "unmatched" : route.toString();
    }

    private static boolean isSuccessfulHealthCheck(String route, int status) {
        return HEALTH_CHECK_ROUTE.equals(route) && status < 500;
    }

    private static long elapsedMillis(long startedAt) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }
}
