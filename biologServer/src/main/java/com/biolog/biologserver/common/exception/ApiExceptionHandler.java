package com.biolog.biologserver.common.exception;

import com.biolog.biologserver.logging.ApiErrorLogging;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

@Order(Ordered.LOWEST_PRECEDENCE)
@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ProblemDetail> handleResponseStatus(
            ResponseStatusException exception, HttpServletRequest request
    ) {
        HttpStatusCode status = exception.getStatusCode();
        if (status.is5xxServerError()) {
            ApiErrorLogging.record(request, exception);
        }
        String detail = exception.getReason() == null || exception.getReason().isBlank()
                ? defaultDetail(status)
                : exception.getReason();
        return response(status, detail, exception.getHeaders());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ProblemDetail> handleInvalidArgument(MethodArgumentNotValidException exception) {
        return response(
                HttpStatus.BAD_REQUEST,
                "입력값이 올바르지 않습니다.",
                HttpHeaders.EMPTY
        );
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ProblemDetail> handleConstraintViolation(ConstraintViolationException exception) {
        return response(
                HttpStatus.BAD_REQUEST,
                "입력값이 올바르지 않습니다.",
                HttpHeaders.EMPTY
        );
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ProblemDetail> handleUnreadableMessage(HttpMessageNotReadableException exception) {
        return response(
                HttpStatus.BAD_REQUEST,
                "요청 형식이 올바르지 않습니다.",
                HttpHeaders.EMPTY
        );
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ProblemDetail> handleArgumentTypeMismatch(
            MethodArgumentTypeMismatchException exception
    ) {
        return response(
                HttpStatus.BAD_REQUEST,
                "경로 또는 요청 값의 형식이 올바르지 않습니다.",
                HttpHeaders.EMPTY
        );
    }

    @ExceptionHandler(org.springframework.dao.OptimisticLockingFailureException.class)
    public org.springframework.http.ResponseEntity<org.springframework.http.ProblemDetail> concurrentUpdate(
            org.springframework.dao.OptimisticLockingFailureException exception) {
        var detail = org.springframework.http.ProblemDetail.forStatusAndDetail(org.springframework.http.HttpStatus.CONFLICT,
                "다른 요청에서 대상 정보를 변경했습니다. 다시 조회한 뒤 처리해주세요.");
        return org.springframework.http.ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT).body(detail);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> handleUnexpected(
            Exception exception,
            HttpServletRequest request
    ) {
        if (exception instanceof ErrorResponse errorResponse) {
            if (errorResponse.getStatusCode().is5xxServerError()) {
                ApiErrorLogging.record(request, exception);
            }
            return response(
                    errorResponse.getStatusCode(),
                    defaultDetail(errorResponse.getStatusCode()),
                    errorResponse.getHeaders()
            );
        }
        ApiErrorLogging.record(request, exception);
        return response(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "서버 오류가 발생했습니다. 잠시 후 다시 시도해주세요.",
                HttpHeaders.EMPTY
        );
    }

    private ResponseEntity<ProblemDetail> response(
            HttpStatusCode status,
            String detail,
            HttpHeaders headers
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title(status));
        return ResponseEntity.status(status).headers(headers).body(problem);
    }

    private String title(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> "잘못된 요청";
            case 401 -> "인증 필요";
            case 403 -> "접근 거부";
            case 404 -> "대상을 찾을 수 없음";
            case 405 -> "허용되지 않는 요청";
            case 409 -> "요청 충돌";
            case 410 -> "삭제된 대상";
            case 413 -> "파일 크기 초과";
            case 415 -> "지원하지 않는 형식";
            case 422 -> "처리할 수 없는 요청";
            case 429 -> "요청 한도 초과";
            default -> status.is5xxServerError() ? "서버 오류" : "요청 처리 실패";
        };
    }

    private String defaultDetail(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> "요청 형식이나 입력값을 확인해주세요.";
            case 401 -> "로그인이 필요합니다.";
            case 403 -> "이 요청을 수행할 권한이 없습니다.";
            case 404 -> "요청한 대상을 찾을 수 없습니다.";
            case 405 -> "허용되지 않는 요청 방식입니다.";
            case 413 -> "업로드할 파일의 크기가 너무 큽니다.";
            case 415 -> "지원하지 않는 요청 형식입니다.";
            default -> status.is5xxServerError()
                    ? "서버 오류가 발생했습니다. 잠시 후 다시 시도해주세요."
                    : "요청을 처리할 수 없습니다.";
        };
    }
}
