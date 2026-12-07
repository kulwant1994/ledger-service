package com.demo.ledger_service.service;

import com.demo.ledger_service.domain.Direction;
import com.demo.ledger_service.domain.JournalEntry;
import com.demo.ledger_service.domain.JournalLine;
import com.demo.ledger_service.dto.CreateJournalEntryRequest;
import com.demo.ledger_service.dto.JournalEntryResponse;
import com.demo.ledger_service.dto.JournalLineRequest;
import com.demo.ledger_service.dto.PageResponse;
import com.demo.ledger_service.exception.EntryNotFoundException;
import com.demo.ledger_service.repository.JournalEntryRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class JournalEntryService {

    private final JournalEntryRepository journalEntryRepository;

    public JournalEntryService(JournalEntryRepository journalEntryRepository) {
        this.journalEntryRepository = journalEntryRepository;
    }

    /** Saves the entry and all its lines in one transaction: all or nothing. */
    @Transactional
    public JournalEntryResponse create(CreateJournalEntryRequest request) {
        JournalEntry entry = new JournalEntry();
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

        JournalEntry saved = journalEntryRepository.save(entry);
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
     * Reversing the same entry twice is still possible here; it is blocked in step D.
     */
    @Transactional
    public JournalEntryResponse reverse(Long id) {
        JournalEntry original = journalEntryRepository.findById(id)
                .orElseThrow(() -> new EntryNotFoundException(id));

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

        JournalEntry saved = journalEntryRepository.save(reversal);
        return JournalEntryResponse.from(saved);
    }

    private static Direction swap(Direction direction) {
        return direction == Direction.DEBIT ? Direction.CREDIT : Direction.DEBIT;
    }
}
