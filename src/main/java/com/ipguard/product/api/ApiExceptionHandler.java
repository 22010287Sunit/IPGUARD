package com.ipguard.product.api;

import com.ipguard.product.service.ProductApiExceptions.Duplicate;
import com.ipguard.product.service.ProductApiExceptions.Forbidden;
import com.ipguard.product.service.ProductApiExceptions.NotFound;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {
    @ExceptionHandler(NotFound.class)
    ResponseEntity<ProblemDetail> notFound(NotFound exception) {
        return problem(HttpStatus.NOT_FOUND, exception.getMessage(), "RESOURCE_NOT_FOUND");
    }

    @ExceptionHandler(Duplicate.class)
    ResponseEntity<ProblemDetail> duplicate(Duplicate exception) {
        return problem(HttpStatus.CONFLICT, exception.getMessage(), "DUPLICATE_RESOURCE");
    }

    @ExceptionHandler(Forbidden.class)
    ResponseEntity<ProblemDetail> forbidden(Forbidden exception) {
        return problem(HttpStatus.FORBIDDEN, exception.getMessage(), "FORBIDDEN");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> integrityConflict(DataIntegrityViolationException exception) {
        return problem(HttpStatus.CONFLICT, "A resource conflicts with an existing database constraint.", "DATA_CONFLICT");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException exception,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return frameworkProblem(exception, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException exception,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return frameworkProblem(exception, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException exception,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return frameworkProblem(exception, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception exception, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        return frameworkProblem(exception, headers, status, request);
    }

    private ResponseEntity<Object> frameworkProblem(Exception exception, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        HttpStatus httpStatus = HttpStatus.valueOf(status.value());
        String detail = status.is4xxClientError()
                ? "Request validation failed or contains invalid values."
                : "The request could not be completed.";
        ProblemDetail body = body(httpStatus, detail, status.is4xxClientError() ? "INVALID_REQUEST" : "REQUEST_FAILED");
        return super.handleExceptionInternal(exception, body, headers, status, request);
    }

    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String detail, String code) {
        return ResponseEntity.status(status).body(body(status, detail, code));
    }

    private ProblemDetail body(HttpStatus status, String detail, String code) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(status.getReasonPhrase());
        problem.setProperty("code", code);
        return problem;
    }
}
