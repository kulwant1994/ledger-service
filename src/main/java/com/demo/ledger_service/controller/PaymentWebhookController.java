package com.demo.ledger_service.controller;

import com.demo.ledger_service.dto.PaymentWebhookResponse;
import com.demo.ledger_service.service.PaymentWebhookService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

@RestController
@RequestMapping("/api/v1/webhooks")
public class PaymentWebhookController {

    private final PaymentWebhookService paymentWebhookService;

    public PaymentWebhookController(PaymentWebhookService paymentWebhookService) {
        this.paymentWebhookService = paymentWebhookService;
    }

    /**
     * POST /api/v1/webhooks/payments with X-Signature: sha256=<hex HMAC of the raw body>.
     * The body is taken as raw bytes (byte[]), NOT as a parsed object: the signature is computed
     * over the exact bytes the provider sent, and parsing and re-serialising would change them.
     */
    @PostMapping("/payments")
    public PaymentWebhookResponse receive(@RequestBody byte[] rawBody,
                                          @RequestHeader(value = "X-Signature", required = false) String signature)
            throws IOException {
        return paymentWebhookService.handle(rawBody, signature);
    }
}
