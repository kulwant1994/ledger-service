package com.demo.ledger_service.dto;

import com.demo.ledger_service.domain.JournalEntry;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * What the API returns for a journal entry.
 * The entity is never returned directly: the line -> entry link would loop forever in JSON.
 */
public class JournalEntryResponse {

    private final Long id;
    private final LocalDate entryDate;
    private final String description;
    private final Instant postedAt;

    // Only in the JSON for a reversal; a normal entry does not show "reversesEntryId": null.
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private final Long reversesEntryId;

    private final List<JournalLineResponse> lines;

    public JournalEntryResponse(Long id, LocalDate entryDate, String description, Instant postedAt,
                                Long reversesEntryId, List<JournalLineResponse> lines) {
        this.id = id;
        this.entryDate = entryDate;
        this.description = description;
        this.postedAt = postedAt;
        this.reversesEntryId = reversesEntryId;
        this.lines = lines;
    }

    public static JournalEntryResponse from(JournalEntry entry) {
        List<JournalLineResponse> lines = entry.getLines().stream()
                .map(JournalLineResponse::from)
                .toList();
        return new JournalEntryResponse(
                entry.getId(),
                entry.getEntryDate(),
                entry.getDescription(),
                entry.getPostedAt(),
                entry.getReversesEntryId(),
                lines);
    }

    public Long getId() {
        return id;
    }

    public LocalDate getEntryDate() {
        return entryDate;
    }

    public String getDescription() {
        return description;
    }

    public Instant getPostedAt() {
        return postedAt;
    }

    public Long getReversesEntryId() {
        return reversesEntryId;
    }

    public List<JournalLineResponse> getLines() {
        return lines;
    }
}
