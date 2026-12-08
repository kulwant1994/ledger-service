package com.demo.ledger_service.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import org.hibernate.annotations.TenantId;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** A journal entry: a date, a description and two or more lines. */
@Entity
@Table(name = "journal_entries")
public class JournalEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // The tenant this row belongs to (agreed extra field, step C).
    // @TenantId: Hibernate fills it in on insert from TenantIdentifierResolver and adds
    // "tenant_id = ?" to every query on this entity. updatable = false: it never changes.
    // Getter only, no setter: the tenant must come from the request, never from code.
    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false, length = 64)
    private String tenantId;

    @Column(name = "entry_date", nullable = false)
    private LocalDate entryDate;

    @Column(nullable = false, length = 500)
    private String description;

    @Column(name = "posted_at", nullable = false)
    private Instant postedAt;

    // Only set on a reversal: the id of the entry it cancels. NULL for a normal entry.
    @Column(name = "reverses_entry_id")
    private Long reversesEntryId;

    // The client's Idempotency-Key header (agreed extra field, step B). NULL for reversals.
    @Column(name = "idempotency_key", length = 100)
    private String idempotencyKey;

    // Saving the entry also saves its lines (cascade PERSIST).
    // Ordered by id = the order the lines were inserted, i.e. the order the caller sent them.
    @OneToMany(mappedBy = "entry", cascade = CascadeType.PERSIST)
    @OrderBy("id")
    private List<JournalLine> lines = new ArrayList<>();

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTenantId() {
        return tenantId;
    }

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

    public Instant getPostedAt() {
        return postedAt;
    }

    public void setPostedAt(Instant postedAt) {
        this.postedAt = postedAt;
    }

    public Long getReversesEntryId() {
        return reversesEntryId;
    }

    public void setReversesEntryId(Long reversesEntryId) {
        this.reversesEntryId = reversesEntryId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public List<JournalLine> getLines() {
        return lines;
    }

    public void setLines(List<JournalLine> lines) {
        this.lines = lines;
    }
}
