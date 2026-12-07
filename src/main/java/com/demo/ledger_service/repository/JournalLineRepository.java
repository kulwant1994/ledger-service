package com.demo.ledger_service.repository;

import com.demo.ledger_service.domain.Direction;
import com.demo.ledger_service.domain.JournalLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;

public interface JournalLineRepository extends JpaRepository<JournalLine, Long> {

    /**
     * Sum of all amounts of one account in one direction (DEBIT or CREDIT),
     * for entries dated on or before asOf. asOf = null means "all dates".
     *
     * The database does the sum: no lines are loaded into Java.
     * Returns null when the account has no lines (SQL SUM of zero rows is NULL).
     */
    @Query("""
            select sum(l.amount) from JournalLine l
            where l.accountCode = :accountCode
              and l.direction = :direction
              and (:asOf is null or l.entry.entryDate <= :asOf)
            """)
    BigDecimal sumAmounts(@Param("accountCode") String accountCode,
                          @Param("direction") Direction direction,
                          @Param("asOf") LocalDate asOf);
}
