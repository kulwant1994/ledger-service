package com.demo.ledger_service.job;

import com.demo.ledger_service.domain.PaymentEvent;
import com.demo.ledger_service.domain.PaymentEventStatus;
import com.demo.ledger_service.repository.PaymentEventRepository;
import com.demo.ledger_service.service.PaymentWebhookService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Recovery (brief, section 5, situation 4): if creating the journal entry failed, the event is
 * still saved as RECEIVED. Every minute this job creates the entry for those events.
 */
@Component
public class PaymentEventRetryJob {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventRetryJob.class);

    private final PaymentEventRepository paymentEventRepository;
    private final PaymentWebhookService paymentWebhookService;

    public PaymentEventRetryJob(PaymentEventRepository paymentEventRepository,
                                PaymentWebhookService paymentWebhookService) {
        this.paymentEventRepository = paymentEventRepository;
        this.paymentWebhookService = paymentWebhookService;
    }

    @Scheduled(fixedDelay = 60_000)   // one minute after the previous run finished
    public void retryStuckEvents() {
        // Only events older than a minute: a newer one may still be inside its webhook request.
        Instant oneMinuteAgo = Instant.now().minus(1, ChronoUnit.MINUTES);
        for (PaymentEvent event : paymentEventRepository.findByStatusAndReceivedAtBefore(PaymentEventStatus.RECEIVED, oneMinuteAgo)) {
            try {
                Long entryId = paymentWebhookService.createEntry(event);
                log.info("Retry job created entry {} for payment event {}", entryId, event.getEventId());
            } catch (RuntimeException e) {
                log.warn("Retry job failed for payment event {}; will try again next minute", event.getEventId(), e);
            }
        }
    }
}
