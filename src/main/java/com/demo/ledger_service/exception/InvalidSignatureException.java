package com.demo.ledger_service.exception;

/** The webhook's X-Signature is missing or wrong. GlobalExceptionHandler turns it into 401; nothing is written. */
public class InvalidSignatureException extends RuntimeException {

    public InvalidSignatureException() {
        super("Missing or invalid X-Signature");
    }
}
