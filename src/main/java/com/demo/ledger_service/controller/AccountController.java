package com.demo.ledger_service.controller;

import com.demo.ledger_service.dto.BalanceResponse;
import com.demo.ledger_service.service.AccountService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    /**
     * GET /api/v1/accounts/{accountCode}/balance?asOf=2026-09-30
     * asOf is optional (yyyy-MM-dd). An account with no lines returns balance "0.00", not 404:
     * the brief treats account codes as plain strings, there is no list of accounts to check against.
     */
    @GetMapping("/{accountCode}/balance")
    public BalanceResponse getBalance(
            @PathVariable String accountCode,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        return accountService.getBalance(accountCode, asOf);
    }
}
