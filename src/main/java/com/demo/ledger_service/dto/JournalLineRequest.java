package com.demo.ledger_service.dto;

import com.demo.ledger_service.domain.Direction;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** One line in the request body. Send amount as a JSON string, e.g. "1500.00". */
public class JournalLineRequest {

    @NotBlank
    @Size(max = 64) // same as the VARCHAR(64) column
    private String accountCode;

    // Always positive; the direction says debit or credit.
    // @Digits matches DECIMAL(19,4): 15 digits before the point, 4 after.
    // Without it, MySQL would silently ROUND an amount like 1.23456 instead of rejecting it.
    @NotNull
    @Positive
    @Digits(integer = 15, fraction = 4)
    private BigDecimal amount;

    @NotNull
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
