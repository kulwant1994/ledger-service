package com.demo.ledger_service.exception;

/**
 * Thrown when an Idempotency-Key that already created an entry comes back with a
 * DIFFERENT request body. That is a client bug (one key reused for two entries), not a retry.
 * GlobalExceptionHandler turns it into 422 Unprocessable Entity.
 */
public class IdempotencyKeyReusedException extends RuntimeException {

    public IdempotencyKeyReusedException(String idempotencyKey) {
        super("Idempotency-Key '" + idempotencyKey + "' was already used for a different request");
    }
}
