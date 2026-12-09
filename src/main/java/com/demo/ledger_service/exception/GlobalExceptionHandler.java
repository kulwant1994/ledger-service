package com.demo.ledger_service.exception;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonMappingException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;

/**
 * Turns exceptions into clear JSON errors, all in one place.
 * Every error uses Spring's ProblemDetail (the RFC 7807 standard):
 *   { "title": "Bad Request", "status": 400, "detail": "...", "instance": "/api/v1/..." }
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** Debits != credits: the request is well-formed but breaks the business rule. */
    @ExceptionHandler(UnbalancedEntryException.class)
    public ProblemDetail handleUnbalanced(UnbalancedEntryException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, e.getMessage());
    }

    /** Webhook: missing or wrong X-Signature. Nothing was written. */
    @ExceptionHandler(InvalidSignatureException.class)
    public ProblemDetail handleInvalidSignature(InvalidSignatureException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, e.getMessage());
    }

    /** Webhook: the signed body is not valid JSON or has a value of the wrong type. */
    @ExceptionHandler(JsonProcessingException.class)
    public ProblemDetail handleBadWebhookJson(JsonProcessingException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Malformed JSON request");
    }

    /** Webhook: a field of the signed body breaks a rule, e.g. a missing eventId or a negative amount. */
    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleInvalidWebhookBody(ConstraintViolationException e) {
        List<String> errors = e.getConstraintViolations().stream()
                .map(violation -> violation.getPropertyPath() + ": " + violation.getMessage())
                .sorted()
                .toList();
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid request");
        problem.setProperty("errors", errors);
        return problem;
    }

    /**
     * The database cannot be reached. 503 tells a caller to try again later; for the payment
     * webhook this makes the provider redeliver the notification, so it is not lost.
     */
    @ExceptionHandler({CannotCreateTransactionException.class, DataAccessResourceFailureException.class})
    public ProblemDetail handleDatabaseDown(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, "Database unavailable, please retry");
    }

    /** The same Idempotency-Key came back with a different body. */
    @ExceptionHandler(IdempotencyKeyReusedException.class)
    public ProblemDetail handleKeyReused(IdempotencyKeyReusedException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, e.getMessage());
    }

    /** Two requests with the same Idempotency-Key at the same moment; this one lost. */
    @ExceptionHandler(DuplicateRequestException.class)
    public ProblemDetail handleDuplicateRequest(DuplicateRequestException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    /** A required header is missing, e.g. no Idempotency-Key on POST /journal-entries. */
    @ExceptionHandler(MissingRequestHeaderException.class)
    public ProblemDetail handleMissingHeader(MissingRequestHeaderException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Missing required header '" + e.getHeaderName() + "'");
    }

    /** The entry already has a reversal. reversalId says which one (left out when unknown). */
    @ExceptionHandler(AlreadyReversedException.class)
    public ProblemDetail handleAlreadyReversed(AlreadyReversedException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        if (e.getReversalId() != null) {
            problem.setProperty("reversalId", e.getReversalId());
        }
        return problem;
    }

    @ExceptionHandler(EntryNotFoundException.class)
    public ProblemDetail handleNotFound(EntryNotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    /** @Valid on the request body failed, e.g. a missing description or a negative amount. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleInvalidBody(MethodArgumentNotValidException e) {
        List<String> errors = e.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())   // "lines[0].amount: must be greater than 0"
                .sorted()
                .toList();
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid request");
        problem.setProperty("errors", errors);
        return problem;
    }

    /** A rule on a query parameter failed, e.g. size=500 when the maximum is 200. */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ProblemDetail handleInvalidParameter(HandlerMethodValidationException e) {
        List<String> errors = e.getAllValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> result.getMethodParameter().getParameterName() + ": " + error.getDefaultMessage()))
                .sorted()
                .toList();
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid request");
        problem.setProperty("errors", errors);
        return problem;
    }

    /**
     * The body is not valid JSON, or a value has the wrong type,
     * e.g. "direction": "CREDT" or "entryDate": "2026-13-01".
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleUnreadableBody(HttpMessageNotReadableException e) {
        if (e.getCause() instanceof JsonMappingException mapping && !mapping.getPath().isEmpty()) {
            return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                    "Invalid value for '" + fieldPath(mapping) + "'");
        }
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Malformed JSON request");
    }

    /** A URL value has the wrong type, e.g. /journal-entries/abc or ?from=not-a-date. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid value for '" + e.getName() + "'");
    }

    /** Builds "lines[1].direction" from Jackson's path (field names and list indexes). */
    private static String fieldPath(JsonMappingException e) {
        StringBuilder path = new StringBuilder();
        for (JsonMappingException.Reference ref : e.getPath()) {
            if (ref.getFieldName() != null) {
                if (!path.isEmpty()) {
                    path.append('.');
                }
                path.append(ref.getFieldName());
            } else {
                path.append('[').append(ref.getIndex()).append(']');
            }
        }
        return path.toString();
    }
}
