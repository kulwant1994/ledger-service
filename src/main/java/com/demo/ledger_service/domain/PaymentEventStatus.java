package com.demo.ledger_service.domain;

/** RECEIVED: stored, journal entry not created yet. PROCESSED: the journal entry exists. */
public enum PaymentEventStatus {
    RECEIVED,
    PROCESSED
}
