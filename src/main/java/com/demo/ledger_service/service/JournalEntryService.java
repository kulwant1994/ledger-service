package com.demo.ledger_service.service;

import com.demo.ledger_service.domain.Direction;
import com.demo.ledger_service.domain.JournalEntry;
import com.demo.ledger_service.domain.JournalLine;
import com.demo.ledger_service.dto.CreateJournalEntryRequest;
import com.demo.ledger_service.dto.JournalEntryResponse;
import com.demo.ledger_service.dto.JournalLineRequest;
import com.demo.ledger_service.dto.PageResponse;
import com.demo.ledger_service.exception.AlreadyReversedException;
import com.demo.ledger_service.exception.DuplicateRequestException;
import com.demo.ledger_service.exception.EntryNotFoundException;
import com.demo.ledger_service.exception.IdempotencyKeyReusedException;
import com.demo.ledger_service.exception.UnbalancedEntryException;
import com.demo.ledger_service.repository.JournalEntryRepository;
import com.demo.ledger_service.util.MoneyUtil;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

@Service
public class JournalEntryService {

    private final JournalEntryRepository journalEntryRepository;

    public JournalEntryService(JournalEntryRepository journalEntryRepository) {
        this.journalEntryRepository = journalEntryRepository;
    }

    /**
     * What create() did: created = true for a new entry (201),
     * false when the key was already used and the saved entry is returned again (200).
     */
    public record CreateResult(JournalEntryResponse entry, boolean created) {
    }

    /**
     * Creates the entry, or returns the one already created with this Idempotency-Key.
     * Entry and lines are saved in one transaction: all or nothing.
     *
     * Two identical requests at the same moment:
     *   1. Both look the key up: not found.
     *   2. Both INSERT. The unique key uq_entry_idempotency_key (V5) lets only one win;
     *      MySQL makes the other wait until the winner commits, then rejects it.
     *   3. The loser gets 409 (DuplicateRequestException). When the client retries,
     *      step 1 finds the winner's entry and returns it with 200.
     * The database holds exactly one entry either way: the unique key is the real guard,
     * the lookup in step 1 only gives a normal retry a friendly answer.
     */
    @Transactional
    public CreateResult create(String idempotencyKey, CreateJournalEntryRequest request) {
        // 1. The normal retry: the first request finished long ago.
        Optional<JournalEntry> existing = journalEntryRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            // A different body under the same key is a client bug, not a retry: returning the
            // other entry would tell the client its new entry was saved when it was not.
            if (!sameRequest(existing.get(), request)) {
                throw new IdempotencyKeyReusedException(idempotencyKey);
            }
            return new CreateResult(JournalEntryResponse.from(existing.get()), false);
        }

        // 2. Not seen yet: insert.
        try {
            return new CreateResult(insert(idempotencyKey, request), true);
        } catch (DataIntegrityViolationException e) {
            // 3. The race: another request with the same key won the unique key.
            // The other constraints on an insert (amount > 0, valid direction) are already
            // checked by validation, so the key is the only one this can be.
            throw new DuplicateRequestException(idempotencyKey);
        }
    }

    /**
     * Is the saved entry what this request asks for? Compares the stored data itself,
     * so no extra "request hash" column is needed. Amounts use compareTo (10.0 = 10.00).
     */
    private static boolean sameRequest(JournalEntry entry, CreateJournalEntryRequest request) {
        if (!entry.getEntryDate().equals(request.getEntryDate())
                || !entry.getDescription().equals(request.getDescription())
                || entry.getLines().size() != request.getLines().size()) {
            return false;
        }
        for (int i = 0; i < entry.getLines().size(); i++) {
            JournalLine saved = entry.getLines().get(i);          // ordered by id = the order they were sent
            JournalLineRequest sent = request.getLines().get(i);
            if (!saved.getAccountCode().equals(sent.getAccountCode())
                    || saved.getDirection() != sent.getDirection()
                    || saved.getAmount().compareTo(sent.getAmount()) != 0) {
                return false;
            }
        }
        return true;
    }

    /** Builds the entry and its lines and saves them (inside create's transaction). */
    private JournalEntryResponse insert(String idempotencyKey, CreateJournalEntryRequest request) {
        JournalEntry entry = new JournalEntry();
        entry.setIdempotencyKey(idempotencyKey);
        entry.setEntryDate(request.getEntryDate());
        entry.setDescription(request.getDescription());
        // MySQL DATETIME(6) keeps microseconds, so drop the nanoseconds here.
        entry.setPostedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));

        for (JournalLineRequest lineRequest : request.getLines()) {
            JournalLine line = new JournalLine();
            line.setAccountCode(lineRequest.getAccountCode());
            line.setDirection(lineRequest.getDirection());
            line.setAmount(lineRequest.getAmount());

            // Set BOTH sides of the link:
            line.setEntry(entry);         // the line holds entry_id; without this the insert fails
            entry.getLines().add(line);   // so the cascade saves the line and the response includes it
        }

        JournalEntry saved = saveBalanced(entry);
        return JournalEntryResponse.from(saved);
    }

    /**
     * Returns one entry with its lines, or throws EntryNotFoundException (404).
     * The transaction keeps the database session open while from() loads the lazy lines.
     */
    @Transactional(readOnly = true)
    public JournalEntryResponse getById(Long id) {
        JournalEntry entry = journalEntryRepository.findById(id)
                .orElseThrow(() -> new EntryNotFoundException(id));
        return JournalEntryResponse.from(entry);
    }

    /**
     * One page of entries, newest date first, optionally between from and to (inclusive).
     * id is the tie-breaker for entries on the same date, so the page order is always the same.
     */
    @Transactional(readOnly = true)
    public PageResponse<JournalEntryResponse> list(LocalDate from, LocalDate to, int page, int size) {
        Sort newestFirst = Sort.by(Sort.Direction.DESC, "entryDate")
                .and(Sort.by(Sort.Direction.DESC, "id"));
        Page<JournalEntry> result = journalEntryRepository.search(from, to, PageRequest.of(page, size, newestFirst));

        List<JournalEntryResponse> content = result.getContent().stream()
                .map(JournalEntryResponse::from)
                .toList();
        return PageResponse.of(result, content);
    }

    /**
     * Creates a NEW entry that cancels the original: same accounts and amounts,
     * debits and credits swapped. The original entry is never changed.
     *
     * Choices (write them in the README):
     * - entryDate = today (UTC): the correction is booked on the day it is made;
     *   the original's date stays as it was.
     * - description = "Reversal of entry {id}".
     * An entry can be reversed only once; a second try gets 409 (AlreadyReversedException).
     */
    @Transactional
    public JournalEntryResponse reverse(Long id) {
        JournalEntry original = journalEntryRepository.findById(id)
                .orElseThrow(() -> new EntryNotFoundException(id));

        // The normal case: the reversal is already saved, so say which entry it is.
        journalEntryRepository.findByReversesEntryId(id).ifPresent(existing -> {
            throw new AlreadyReversedException(id, existing.getId());
        });

        JournalEntry reversal = new JournalEntry();
        reversal.setEntryDate(LocalDate.now(ZoneOffset.UTC));
        reversal.setDescription("Reversal of entry " + original.getId());
        reversal.setPostedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        reversal.setReversesEntryId(original.getId());   // the link between the two entries

        for (JournalLine originalLine : original.getLines()) {
            JournalLine line = new JournalLine();
            line.setAccountCode(originalLine.getAccountCode());
            line.setAmount(originalLine.getAmount());
            line.setDirection(swap(originalLine.getDirection()));

            // Set BOTH sides of the link (same as in create).
            line.setEntry(reversal);
            reversal.getLines().add(line);
        }

        try {
            JournalEntry saved = saveBalanced(reversal);
            return JournalEntryResponse.from(saved);
        } catch (DataIntegrityViolationException e) {
            // The race: two requests both passed the check above at the same moment.
            // The unique key uq_reversal_once (V4) let only the first one save; this is the second.
            // It is the only unique key a reversal insert can break, so this is always that case.
            throw new AlreadyReversedException(id, null);
        }
    }

    private static Direction swap(Direction direction) {
        return direction == Direction.DEBIT ? Direction.CREDIT : Direction.DEBIT;
    }

    /**
     * THE balance rule: total debits must equal total credits, or nothing is saved.
     *
     * Why here and not on the DTO: every way of creating an entry (the API, a reversal,
     * and later the payment webhook) goes through this one method before reaching the
     * database. A DTO check would only protect the API request.
     * Always save entries through this method, never with journalEntryRepository.save directly.
     */
    private JournalEntry saveBalanced(JournalEntry entry) {
        BigDecimal totalDebits = BigDecimal.ZERO;
        BigDecimal totalCredits = BigDecimal.ZERO;
        for (JournalLine line : entry.getLines()) {
            if (line.getDirection() == Direction.DEBIT) {
                totalDebits = totalDebits.add(line.getAmount());
            } else {
                totalCredits = totalCredits.add(line.getAmount());
            }
        }

        // compareTo, not equals: new BigDecimal("10.0").equals(new BigDecimal("10.00")) is FALSE
        // (equals also compares the number of decimals), but compareTo says they are equal.
        if (totalDebits.compareTo(totalCredits) != 0) {
            throw new UnbalancedEntryException("Total debits (" + MoneyUtil.format(totalDebits)
                    + ") must equal total credits (" + MoneyUtil.format(totalCredits) + ")");
        }
        return journalEntryRepository.save(entry);
    }
}
