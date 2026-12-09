package com.demo.ledger_service.service;

import com.demo.ledger_service.config.TenantContext;
import com.demo.ledger_service.domain.Direction;
import com.demo.ledger_service.domain.PaymentEvent;
import com.demo.ledger_service.domain.PaymentEventStatus;
import com.demo.ledger_service.dto.CreateJournalEntryRequest;
import com.demo.ledger_service.dto.JournalLineRequest;
import com.demo.ledger_service.dto.PaymentWebhookRequest;
import com.demo.ledger_service.dto.PaymentWebhookResponse;
import com.demo.ledger_service.exception.InvalidSignatureException;
import com.demo.ledger_service.repository.PaymentEventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

/**
 * Turns a payment notification into one journal entry.
 * The provider gets 200 only after the event is saved, so a 200 always means
 * "the payment is stored and will be booked". If saving fails (database down) it gets 503 and retries.
 */
@Service
public class PaymentWebhookService {

    private static final Logger log = LoggerFactory.getLogger(PaymentWebhookService.class);

    // Fixed account codes, as the brief allows (section 5).
    private static final String BANK_ACCOUNT = "1000-BANK";
    private static final String REVENUE_ACCOUNT = "4000-SALES";

    private final PaymentEventRepository paymentEventRepository;
    private final JournalEntryService journalEntryService;
    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final String secret;

    public PaymentWebhookService(PaymentEventRepository paymentEventRepository,
                                 JournalEntryService journalEntryService,
                                 ObjectMapper objectMapper,
                                 Validator validator,
                                 @Value("${ledger.webhook.secret}") String secret) {
        this.paymentEventRepository = paymentEventRepository;
        this.journalEntryService = journalEntryService;
        this.objectMapper = objectMapper;
        this.validator = validator;
        this.secret = secret;
    }

    public PaymentWebhookResponse handle(byte[] rawBody, String signature) throws IOException {
        // 1. Check the signature over the raw bytes, before anything else.
        if (!isValidSignature(rawBody, signature)) {
            throw new InvalidSignatureException();                       // 401, nothing saved
        }

        // 2. Read and validate the body.
        PaymentWebhookRequest request = objectMapper.readValue(rawBody, PaymentWebhookRequest.class);
        validate(request);                                               // 400 if bad

        // 3. Already received? Then do nothing.
        if (paymentEventRepository.existsByEventId(request.getEventId())) {
            return PaymentWebhookResponse.duplicate();
        }

        // 4. Save the event first, so the payment can never be lost.
        PaymentEvent event;
        try {
            event = paymentEventRepository.save(toEvent(request));
        } catch (DataIntegrityViolationException e) {
            // The same event arrived twice at the same moment: both passed step 3,
            // but UNIQUE(event_id) let only one save. This is the second one.
            return PaymentWebhookResponse.duplicate();
        }

        // 5. Create the journal entry. If it fails, the event stays RECEIVED
        //    and PaymentEventRetryJob creates the entry later.
        try {
            return PaymentWebhookResponse.processed(createEntry(event));
        } catch (RuntimeException e) {
            log.warn("Entry for payment event {} failed; the retry job will try again", event.getEventId(), e);
            return PaymentWebhookResponse.accepted();
        }
    }

    /**
     * Books the payment (debit bank, credit revenue) and marks the event PROCESSED.
     * Also used by the retry job. Safe to run twice for the same event: the entry's
     * Idempotency-Key is "payment:<eventId>", so the second run returns the same entry.
     */
    public Long createEntry(PaymentEvent event) {
        // No X-Tenant-Id header on a webhook: the tenant comes from the signed body.
        TenantContext.set(event.getTenantId());
        try {
            CreateJournalEntryRequest entry = new CreateJournalEntryRequest();
            entry.setEntryDate(event.getSettledAt().atZone(ZoneOffset.UTC).toLocalDate());
            entry.setDescription("Payment " + event.getEventId());
            entry.setLines(List.of(
                    line(BANK_ACCOUNT, Direction.DEBIT, event),
                    line(REVENUE_ACCOUNT, Direction.CREDIT, event)));

            Long entryId = journalEntryService.create("payment:" + event.getEventId(), entry).entry().getId();

            event.setStatus(PaymentEventStatus.PROCESSED);
            event.setEntryId(entryId);
            paymentEventRepository.save(event);
            return entryId;
        } finally {
            TenantContext.clear();
        }
    }

    /** "sha256=" + hex HMAC-SHA256 of the body with the shared secret. MessageDigest.isEqual compares in constant time. */
    private boolean isValidSignature(byte[] rawBody, String signature) {
        if (signature == null) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = "sha256=" + HexFormat.of().formatHex(mac.doFinal(rawBody));
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                    signature.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }

    /** The same checks @Valid would run; done by hand because the body arrives as raw bytes. */
    private void validate(PaymentWebhookRequest request) {
        Set<ConstraintViolation<PaymentWebhookRequest>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
    }

    private static PaymentEvent toEvent(PaymentWebhookRequest request) {
        PaymentEvent event = new PaymentEvent();
        event.setEventId(request.getEventId());
        event.setTenantId(request.getTenantId());
        event.setAmount(request.getAmount());
        event.setCurrency(request.getCurrency());
        event.setSettledAt(request.getSettledAt().truncatedTo(ChronoUnit.MICROS));
        event.setStatus(PaymentEventStatus.RECEIVED);
        event.setReceivedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        return event;
    }

    private static JournalLineRequest line(String accountCode, Direction direction, PaymentEvent event) {
        JournalLineRequest line = new JournalLineRequest();
        line.setAccountCode(accountCode);
        line.setDirection(direction);
        line.setAmount(event.getAmount());
        return line;
    }
}
