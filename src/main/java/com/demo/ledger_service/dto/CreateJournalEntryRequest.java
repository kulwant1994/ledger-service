package com.demo.ledger_service.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public class CreateJournalEntryRequest {

    @NotNull
    private LocalDate entryDate;

    @NotBlank
    @Size(max = 500) 
    private String description;

    @NotNull
    @Size(min = 2, message = "must have at least 2 lines")
    @Valid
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
