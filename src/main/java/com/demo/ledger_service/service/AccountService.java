package com.demo.ledger_service.service;

import com.demo.ledger_service.domain.Direction;
import com.demo.ledger_service.dto.BalanceResponse;
import com.demo.ledger_service.repository.JournalLineRepository;
import com.demo.ledger_service.util.MoneyUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

@Service
public class AccountService {

    private final JournalLineRepository journalLineRepository;

    public AccountService(JournalLineRepository journalLineRepository) {
        this.journalLineRepository = journalLineRepository;
    }

    /** Balance = total debits - total credits for the account, up to asOf (inclusive) if given. */
    @Transactional(readOnly = true)
    public BalanceResponse getBalance(String accountCode, LocalDate asOf) {
        BigDecimal debits = orZero(journalLineRepository.sumAmounts(accountCode, Direction.DEBIT, asOf));
        BigDecimal credits = orZero(journalLineRepository.sumAmounts(accountCode, Direction.CREDIT, asOf));

        BigDecimal balance = debits.subtract(credits);
        return new BalanceResponse(accountCode, asOf, MoneyUtil.format(balance));
    }

    /** SUM over zero rows is NULL in SQL: an account with no lines has balance 0. */
    private static BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
