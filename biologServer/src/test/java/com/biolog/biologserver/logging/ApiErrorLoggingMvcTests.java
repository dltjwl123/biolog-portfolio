package com.biolog.biologserver.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.biolog.biologserver.common.exception.ApiExceptionHandler;
import com.biolog.biologserver.identification.exception.IdentificationExceptionHandler;
import com.biolog.biologserver.identification.exception.PlantNetException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

class ApiErrorLoggingMvcTests {
    private final Logger logger = (Logger) LoggerFactory.getLogger(ApiRequestLoggingFilter.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        appender.start();
        logger.addAppender(appender);
        mvc = MockMvcBuilders.standaloneSetup(new FailureController())
                .setControllerAdvice(new ApiExceptionHandler(), new IdentificationExceptionHandler())
                .addFilters(new ApiRequestLoggingFilter())
                .build();
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
        appender.stop();
        MDC.remove("requestId");
    }

    @Test
    void logsHandledServerErrorsExactlyOnceWithTheirStacksAndRequestIds() throws Exception {
        for (String scenario : new String[]{"unexpected", "status", "error-response", "upstream", "configuration"}) {
            appender.list.clear();
            MvcResult result = mvc.perform(get("/api/failures/" + scenario)
                            .header("X-Request-ID", "untrusted-incoming-id")
                            .header("Authorization", "Bearer private-token")
                            .queryParam("query", "private-query"))
                    .andReturn();

            String requestId = result.getResponse().getHeader("X-Request-ID");
            assertThat(UUID.fromString(requestId).toString()).isEqualTo(requestId);
            assertThat(appender.list).hasSize(1);
            ILoggingEvent event = appender.list.getFirst();
            assertThat(event.getLevel()).isEqualTo(Level.ERROR);
            assertThat(event.getFormattedMessage()).contains("requestId=" + requestId,
                            "route=/api/failures/" + scenario, "handler=FailureController#", "authType=bearer",
                            "status=" + result.getResponse().getStatus())
                    .doesNotContain("private-token", "private-query", "untrusted-incoming-id", "private-failure");
            assertThat(event.getThrowableProxy()).isNotNull();
            assertThat(event.getMDCPropertyMap()).containsEntry("requestId", requestId);
            assertThat(MDC.get("requestId")).isNull();
        }
    }

    @Test
    void logsServerErrorWithoutExceptionAndKeepsClientErrorsAtInfo() throws Exception {
        mvc.perform(get("/api/failures/bare")).andReturn();
        assertThat(appender.list.getFirst().getLevel()).isEqualTo(Level.ERROR);
        assertThat(appender.list.getFirst().getFormattedMessage()).contains("status=503", "exceptionType=none");
        appender.list.clear();

        mvc.perform(get("/api/failures/client")).andReturn();
        assertThat(appender.list).hasSize(1);
        assertThat(appender.list.getFirst().getLevel()).isEqualTo(Level.INFO);
        assertThat(appender.list.getFirst().getThrowableProxy()).isNull();
    }

    @Test
    void clearsExistingMdcAndUsesDifferentIdsForConsecutiveRequests() throws Exception {
        MDC.put("requestId", "outer-context");
        String first = mvc.perform(get("/api/failures/bare")).andReturn()
                .getResponse().getHeader("X-Request-ID");
        assertThat(first).isNotEqualTo("outer-context");
        assertThat(appender.list.getFirst().getMDCPropertyMap()).containsEntry("requestId", first);
        assertThat(MDC.get("requestId")).isNull();
        String second = mvc.perform(get("/api/failures/bare")).andReturn()
                .getResponse().getHeader("X-Request-ID");
        assertThat(first).isNotEqualTo(second);
        assertThat(MDC.get("requestId")).isNull();
    }

    @RestController
    static class FailureController {
        @GetMapping("/api/failures/unexpected")
        String unexpected() {
            throw new IllegalStateException("private-failure", new IllegalArgumentException("private-cause"));
        }

        @GetMapping("/api/failures/status")
        String status() {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "temporarily unavailable");
        }

        @GetMapping("/api/failures/error-response")
        String errorResponse() {
            throw new org.springframework.web.ErrorResponseException(HttpStatus.INTERNAL_SERVER_ERROR);
        }

        @GetMapping("/api/failures/upstream")
        String upstream() {
            throw new PlantNetException.Unavailable("temporarily unavailable", new IllegalStateException("private-cause"));
        }

        @GetMapping("/api/failures/configuration")
        String configuration() {
            throw new PlantNetException.Configuration("configuration unavailable");
        }

        @GetMapping("/api/failures/bare")
        ResponseEntity<Void> bare() {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }

        @GetMapping("/api/failures/client")
        String client() {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid request");
        }
    }
}
