package com.demo.ledger_service.dto;

import com.demo.ledger_service.domain.Direction;
import com.demo.ledger_service.domain.JournalLine;
import com.demo.ledger_service.util.MoneyUtil;

/** One line in the response. The amount is a string so no client parses it as a float. */
public class JournalLineResponse {

    private final String accountCode;
    private final Direction direction;
    private final String amount;

    public JournalLineResponse(String accountCode, Direction direction, String amount) {
        this.accountCode = accountCode;
        this.direction = direction;
        this.amount = amount;
    }

    public static JournalLineResponse from(JournalLine line) {
        return new JournalLineResponse(
                line.getAccountCode(),
                line.getDirection(),
                MoneyUtil.format(line.getAmount()));
    }

    public String getAccountCode() {
        return accountCode;
    }

    public Direction getDirection() {
        return direction;
    }

    public String getAmount() {
        return amount;
    }
}
