package com.demo.ledger_service.dto;

import java.time.LocalDate;
import java.util.List;

/** Body of POST /api/v1/journal-entries. */
public class CreateJournalEntryRequest {

    private LocalDate entryDate;
    private String description;
    private List<JournalLineRequest> lines;

    public LocalDate getEntryDate() {
        return entryDate;
    }

    public void setEntryDate(LocalDate entryDate) {
        this.entryDate = entryDate;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public List<JournalLineRequest> getLines() {
        return lines;
    }

    public void setLines(List<JournalLineRequest> lines) {
        this.lines = lines;
    }
}
