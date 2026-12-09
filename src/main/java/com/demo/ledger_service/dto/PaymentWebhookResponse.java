package com.demo.ledger_service.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * The webhook's answer. Always sent with 200 once the event is safely stored:
 *  - PROCESSED: the journal entry was created (entryId);
 *  - DUPLICATE: this event was already received earlier, nothing new was created;
 *  - ACCEPTED: stored, but creating the entry failed; the retry job will create it later.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PaymentWebhookResponse(String status, Long entryId) {

    public static PaymentWebhookResponse processed(Long entryId) {
        return new PaymentWebhookResponse("PROCESSED", entryId);
    }

    public static PaymentWebhookResponse duplicate() {
        return new PaymentWebhookResponse("DUPLICATE", null);
    }

    public static PaymentWebhookResponse accepted() {
        return new PaymentWebhookResponse("ACCEPTED", null);
    }
}
