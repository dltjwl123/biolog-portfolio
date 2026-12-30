package com.biolog.biologserver.identification.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IdentificationExceptionHandlerTests {
    private final IdentificationExceptionHandler handler = new IdentificationExceptionHandler();

    @Test
    void mapsNoPlantFoundToUnprocessableContent() {
        ResponseEntity<ProblemDetail> response = handler.handleNoPlantFound(
                new PlantNetException.NoPlantFound()
        );

        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, response.getStatusCode());
    }

    @Test
    void mapsQuotaExceededAndPreservesRetryAfter() {
        ResponseEntity<ProblemDetail> response = handler.handleQuotaExceeded(
                new PlantNetException.QuotaExceeded("Thu, 07 Aug 2026 00:00:00 GMT")
        );

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, response.getStatusCode());
        assertEquals("Thu, 07 Aug 2026 00:00:00 GMT", response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER));
    }

    @Test
    void mapsConfigurationFailureToServiceUnavailable() {
        ResponseEntity<ProblemDetail> response = handler.handleConfiguration(
                new PlantNetException.Configuration("설정 오류"),
                new MockHttpServletRequest("POST", "/api/identifications")
        );

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
    }

    @Test
    void mapsUpstreamFailureToBadGateway() {
        ResponseEntity<ProblemDetail> response = handler.handleUnavailable(
                new PlantNetException.Unavailable("외부 API 오류"),
                new MockHttpServletRequest("POST", "/api/identifications")
        );

        assertEquals(HttpStatus.BAD_GATEWAY, response.getStatusCode());
    }
}
