package com.biolog.biologserver.common.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;

class ApiExceptionHandlerTests {
    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    void exposesExpectedResponseStatusReasonAsProblemDetail() {
        ResponseEntity<ProblemDetail> response = handler.handleResponseStatus(
                new ResponseStatusException(HttpStatus.CONFLICT, "이미 접수된 신고입니다."),
                new MockHttpServletRequest("POST", "/api/reports")
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getTitle()).isEqualTo("요청 충돌");
        assertThat(response.getBody().getDetail()).isEqualTo("이미 접수된 신고입니다.");
    }

    @Test
    void hidesUnexpectedExceptionDetails() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/test");

        ResponseEntity<ProblemDetail> response = handler.handleUnexpected(
                new IllegalStateException("database-password-must-not-leak"),
                request
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getTitle()).isEqualTo("서버 오류");
        assertThat(response.getBody().getDetail())
                .isEqualTo("서버 오류가 발생했습니다. 잠시 후 다시 시도해주세요.")
                .doesNotContain("database-password-must-not-leak");
    }

    @Test
    void returnsBadRequestForInvalidPathVariableType() {
        MethodArgumentTypeMismatchException exception = new MethodArgumentTypeMismatchException(
                "{{caseId}}",
                java.util.UUID.class,
                "caseId",
                null,
                new IllegalArgumentException("Invalid UUID")
        );

        ResponseEntity<ProblemDetail> response = handler.handleArgumentTypeMismatch(exception);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getDetail())
                .isEqualTo("경로 또는 요청 값의 형식이 올바르지 않습니다.");
    }
}
