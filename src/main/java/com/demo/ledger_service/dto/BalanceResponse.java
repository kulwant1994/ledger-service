package com.demo.ledger_service.dto;

import java.time.LocalDate;

/** Response of GET /api/v1/accounts/{accountCode}/balance. balance = total debits - total credits. */
public class BalanceResponse {

    private final String accountCode;
    private final LocalDate asOf;    // null = all dates
    private final String balance;    // a string, like every amount in this API

    public BalanceResponse(String accountCode, LocalDate asOf, String balance) {
        this.accountCode = accountCode;
        this.asOf = asOf;
        this.balance = balance;
    }

    public String getAccountCode() {
        return accountCode;
    }

    public LocalDate getAsOf() {
        return asOf;
    }

    public String getBalance() {
        return balance;
    }
}
