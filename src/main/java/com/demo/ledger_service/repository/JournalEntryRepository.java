package com.demo.ledger_service.repository;

import com.demo.ledger_service.domain.JournalEntry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;

public interface JournalEntryRepository extends JpaRepository<JournalEntry, Long> {

    @Query("""
            select e from JournalEntry e
            where (:from is null or e.entryDate >= :from)
              and (:to is null or e.entryDate <= :to)
            """)
    Page<JournalEntry> search(@Param("from") LocalDate from,
                              @Param("to") LocalDate to,
                              Pageable pageable);
}
