package com.demo.ledger_service.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** Thrown when a journal entry does not exist. Spring turns it into a 404 Not Found. */
@ResponseStatus(HttpStatus.NOT_FOUND)
public class EntryNotFoundException extends RuntimeException {

    public EntryNotFoundException(Long id) {
        super("Journal entry " + id + " not found");
    }
}
