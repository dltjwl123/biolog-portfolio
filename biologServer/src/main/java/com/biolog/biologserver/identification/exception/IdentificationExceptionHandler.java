package com.biolog.biologserver.identification.exception;

import com.biolog.biologserver.logging.ApiErrorLogging;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class IdentificationExceptionHandler {
    @ExceptionHandler(PlantNetException.NoPlantFound.class)
    ResponseEntity<ProblemDetail> handleNoPlantFound(PlantNetException.NoPlantFound exception) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage());
    }

    @ExceptionHandler(PlantNetException.QuotaExceeded.class)
    ResponseEntity<ProblemDetail> handleQuotaExceeded(PlantNetException.QuotaExceeded exception) {
        ResponseEntity.BodyBuilder response = ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS);
        if (exception.retryAfter() != null && !exception.retryAfter().isBlank()) {
            response.header(HttpHeaders.RETRY_AFTER, exception.retryAfter());
        }
        return response.body(problemDetail(HttpStatus.TOO_MANY_REQUESTS, exception.getMessage()));
    }

    @ExceptionHandler(PlantNetException.Configuration.class)
    ResponseEntity<ProblemDetail> handleConfiguration(
            PlantNetException.Configuration exception, HttpServletRequest request
    ) {
        ApiErrorLogging.record(request, exception);
        return problem(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
    }

    @ExceptionHandler(PlantNetException.Unavailable.class)
    ResponseEntity<ProblemDetail> handleUnavailable(
            PlantNetException.Unavailable exception, HttpServletRequest request
    ) {
        ApiErrorLogging.record(request, exception);
        return problem(HttpStatus.BAD_GATEWAY, exception.getMessage());
    }

    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String detail) {
        return ResponseEntity.status(status).body(problemDetail(status, detail));
    }

    private ProblemDetail problemDetail(HttpStatus status, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle("식물 동정 요청 실패");
        return problem;
    }
}
