package com.demo.ledger_service.exception;

/**
 * Thrown when total debits do not equal total credits (brief, section 2: "the one rule
 * that can never be broken"). GlobalExceptionHandler turns it into 422 Unprocessable Entity:
 * the JSON is valid, but the entry breaks a business rule.
 */
public class UnbalancedEntryException extends RuntimeException {

    public UnbalancedEntryException(String message) {
        super(message);
    }
}
