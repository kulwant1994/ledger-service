package com.demo.ledger_service.exception;

/** Thrown when a journal entry does not exist. GlobalExceptionHandler turns it into 404 Not Found. */
public class EntryNotFoundException extends RuntimeException {

    public EntryNotFoundException(Long id) {
        super("Journal entry " + id + " not found");
    }
}
