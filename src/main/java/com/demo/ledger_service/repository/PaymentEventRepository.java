package com.demo.ledger_service.repository;

import com.demo.ledger_service.domain.PaymentEvent;
import com.demo.ledger_service.domain.PaymentEventStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface PaymentEventRepository extends JpaRepository<PaymentEvent, Long> {

    /** Has this notification been received before? Uses the unique key uq_payment_event_id (V7). */
    boolean existsByEventId(String eventId);

    /** For the retry job: events still waiting for their journal entry, received before the given time. */
    List<PaymentEvent> findByStatusAndReceivedAtBefore(PaymentEventStatus status, Instant receivedBefore);
}
