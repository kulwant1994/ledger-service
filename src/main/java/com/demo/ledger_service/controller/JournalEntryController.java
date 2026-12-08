package com.demo.ledger_service.controller;

import com.demo.ledger_service.dto.CreateJournalEntryRequest;
import com.demo.ledger_service.dto.JournalEntryResponse;
import com.demo.ledger_service.dto.PageResponse;
import com.demo.ledger_service.service.JournalEntryService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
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

    /**
     * POST /api/v1/journal-entries with the header Idempotency-Key (required).
     * 201 Created for a new entry; 200 OK with the SAME entry when the key was already used
     * (a retry after a timeout), so the client can tell the two apart.
     * @Valid runs the checks on CreateJournalEntryRequest first; a bad request gets 400
     * and never reaches the service.
     *
     * The key is required, not optional: an optional key means a client that forgets it
     * gets duplicates again, and the brief calls duplicates the most important problem.
     */
    @PostMapping
    public ResponseEntity<JournalEntryResponse> create(
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String idempotencyKey,
            @Valid @RequestBody CreateJournalEntryRequest request) {
        JournalEntryService.CreateResult result = journalEntryService.create(idempotencyKey, request);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.entry());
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
     * size is capped at 200, so one call cannot load the whole table.
     */
    @GetMapping
    public PageResponse<JournalEntryResponse> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(200) int size) {
        return journalEntryService.list(from, to, page, size);
    }
}
