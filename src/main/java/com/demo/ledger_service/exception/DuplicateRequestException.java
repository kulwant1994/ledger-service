package com.demo.ledger_service.exception;

/**
 * Thrown when two requests with the same Idempotency-Key arrive at the same moment and the
 * other one saved first (the database unique key rejected this one). Nothing was saved by
 * this request. GlobalExceptionHandler turns it into 409 Conflict; when the client retries,
 * it gets the saved entry with 200.
 */
public class DuplicateRequestException extends RuntimeException {

    public DuplicateRequestException(String idempotencyKey) {
        super("A request with Idempotency-Key '" + idempotencyKey
                + "' was processed at the same time; retry to get the saved entry");
    }
}
