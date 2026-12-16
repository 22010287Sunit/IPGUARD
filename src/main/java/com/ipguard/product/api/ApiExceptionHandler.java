package com.ipguard.product.api;

import com.ipguard.product.service.ProductApiExceptions.Duplicate;
import com.ipguard.product.service.ProductApiExceptions.Conflict;
import com.ipguard.product.service.ProductApiExceptions.BadRequest;
import com.ipguard.product.service.ProductApiExceptions.Forbidden;
import com.ipguard.product.service.ProductApiExceptions.NotFound;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import java.net.URI;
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
        return problem(HttpStatus.CONFLICT, exception.getMessage(), exception.getCode());
    }

    @ExceptionHandler(Conflict.class)
    ResponseEntity<ProblemDetail> conflict(Conflict exception) {
        return problem(HttpStatus.CONFLICT, exception.getMessage(), exception.getCode());
    }

    @ExceptionHandler(BadRequest.class)
    ResponseEntity<ProblemDetail> badRequest(BadRequest exception) {
        return problem(HttpStatus.BAD_REQUEST, exception.getMessage(), exception.getCode());
    }

    @ExceptionHandler(Forbidden.class)
    ResponseEntity<ProblemDetail> forbidden(Forbidden exception) {
        ResponseEntity<ProblemDetail> response = problem(HttpStatus.FORBIDDEN, exception.getMessage(), "FORBIDDEN");
        // Do not echo the requested resource path in forbidden responses. This keeps
        // inaccessible and nonexistent IDs indistinguishable in the response body.
        response.getBody().setInstance(URI.create("/api/protected-resource"));
        return response;
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> integrityConflict(DataIntegrityViolationException exception) {
        String rootMessage = exception.getMostSpecificCause().getMessage();
        if (rootMessage != null && rootMessage.toLowerCase(java.util.Locale.ROOT).contains("uq_patent_status_observation_supersedes")) {
            return problem(HttpStatus.CONFLICT, "This observation has already been superseded.", "OBSERVATION_ALREADY_SUPERSEDED");
        }
        if (rootMessage != null && rootMessage.toLowerCase(java.util.Locale.ROOT).contains("uq_patent_record_identity")) {
            return problem(HttpStatus.CONFLICT, "A patent with this jurisdiction, normalized identifier, and record kind already exists.", "DUPLICATE_PATENT");
        }
        if (rootMessage != null && rootMessage.toLowerCase(java.util.Locale.ROOT).contains("uq_product_patent_association")) {
            return problem(HttpStatus.CONFLICT,
                    "An association already exists for this product, patent, and association type.", "DUPLICATE_ASSOCIATION");
        }
        return problem(HttpStatus.CONFLICT, "A resource conflicts with an existing database constraint.", "DATA_CONFLICT");
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ProblemDetail> persistenceFailure(DataAccessException exception) {
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "The operation could not be completed.", "PERSISTENCE_FAILURE");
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
