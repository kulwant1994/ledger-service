package com.demo.ledger_service.dto;

import com.demo.ledger_service.domain.Direction;

import java.math.BigDecimal;

/** One line in the request body. Send amount as a JSON string, e.g. "1500.00". */
public class JournalLineRequest {

    private String accountCode;
    private BigDecimal amount;
    private Direction direction;

    public String getAccountCode() {
        return accountCode;
    }

    public void setAccountCode(String accountCode) {
        this.accountCode = accountCode;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public Direction getDirection() {
        return direction;
    }

    public void setDirection(Direction direction) {
        this.direction = direction;
    }
}
