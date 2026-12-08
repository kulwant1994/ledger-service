package com.demo.ledger_service.exception;

/**
 * Thrown when an entry that already has a reversal is reversed again.
 * GlobalExceptionHandler turns it into 409 Conflict: the request is fine,
 * but it clashes with the current state of the data.
 */
public class AlreadyReversedException extends RuntimeException {

    /** The id of the reversal that already exists, or null when it is not known (the race case). */
    private final Long reversalId;

    public AlreadyReversedException(Long entryId, Long reversalId) {
        super("Journal entry " + entryId + " has already been reversed"
                + (reversalId != null ? " by entry " + reversalId : ""));
        this.reversalId = reversalId;
    }

    public Long getReversalId() {
        return reversalId;
    }
}
