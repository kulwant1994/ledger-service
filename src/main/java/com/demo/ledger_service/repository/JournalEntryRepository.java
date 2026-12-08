package com.demo.ledger_service.repository;

import com.demo.ledger_service.domain.JournalEntry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;

public interface JournalEntryRepository extends JpaRepository<JournalEntry, Long> {

    /**
     * Replaces the built-in findById, which uses entityManager.find(). Hibernate's @TenantId
     * adds "tenant_id = ?" to QUERIES but not to lookups by primary key, so the built-in
     * findById returned another tenant's entry (found by testing). As a JPQL query it is filtered.
     * Do not use getReferenceById or entityManager.find for the same reason.
     */
    @Override
    @Query("select e from JournalEntry e where e.id = :id")
    Optional<JournalEntry> findById(@Param("id") Long id);

    /**
     * Entries between two dates (both inclusive). A null date means "no limit on that side",
     * so one query covers all four cases: no filter, only from, only to, both.
     * Sorting and paging come from the Pageable.
     */
    @Query("""
            select e from JournalEntry e
            where (:from is null or e.entryDate >= :from)
              and (:to is null or e.entryDate <= :to)
            """)
    Page<JournalEntry> search(@Param("from") LocalDate from,
                              @Param("to") LocalDate to,
                              Pageable pageable);

    /**
     * The reversal of an entry, if there is one. Spring builds the query from the name:
     * where reverses_entry_id = ?, which uses the unique key uq_reversal_once (V4).
     */
    Optional<JournalEntry> findByReversesEntryId(Long reversesEntryId);

    /** The entry created with this Idempotency-Key, if any. Uses the unique key uq_entry_idempotency_key (V5). */
    Optional<JournalEntry> findByIdempotencyKey(String idempotencyKey);
}
