package com.demo.ledger_service.controller;

import com.demo.ledger_service.dto.CreateJournalEntryRequest;
import com.demo.ledger_service.dto.JournalEntryResponse;
import com.demo.ledger_service.dto.PageResponse;
import com.demo.ledger_service.service.JournalEntryService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/journal-entries")
public class JournalEntryController {

    private final JournalEntryService journalEntryService;

    public JournalEntryController(JournalEntryService journalEntryService) {
        this.journalEntryService = journalEntryService;
    }

    /** POST /api/v1/journal-entries: creates a journal entry and returns it with 201 Created. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JournalEntryResponse create(@RequestBody CreateJournalEntryRequest request) {
        return journalEntryService.create(request);
    }

    /** GET /api/v1/journal-entries/{id}: returns one entry (200) or 404 if it does not exist. */
    @GetMapping("/{id}")
    public JournalEntryResponse getById(@PathVariable Long id) {
        return journalEntryService.getById(id);
    }

    /**
     * POST /api/v1/journal-entries/{id}/reverse: creates the reversing entry (201) or 404.
     * No request body: everything is copied from the original entry.
     */
    @PostMapping("/{id}/reverse")
    @ResponseStatus(HttpStatus.CREATED)
    public JournalEntryResponse reverse(@PathVariable Long id) {
        return journalEntryService.reverse(id);
    }

    /**
     * GET /api/v1/journal-entries?from=2026-09-01&to=2026-09-30&page=0&size=20
     * from and to are optional (format yyyy-MM-dd); page starts at 0.
     */
    @GetMapping
    public PageResponse<JournalEntryResponse> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return journalEntryService.list(from, to, page, size);
    }
}
