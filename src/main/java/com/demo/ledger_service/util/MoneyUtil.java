package com.demo.ledger_service.util;

import java.math.BigDecimal;

/** Turns money into the string the API returns. */
public final class MoneyUtil {

    private MoneyUtil() {
    }

    /**
     * Always at least 2 decimals, never rounded:
     * 10000 -> "10000.00", 10000.0000 (from MySQL DECIMAL(19,4)) -> "10000.00", 12.3456 -> "12.3456".
     * Without this, the same amount would come back as "10000.00" from POST
     * but "10000.0000" from GET (MySQL returns all 4 decimals of the column).
     */
    public static String format(BigDecimal amount) {
        BigDecimal stripped = amount.stripTrailingZeros();
        if (stripped.scale() < 2) {
            stripped = stripped.setScale(2); // only adds zeros, so nothing is rounded
        }
        return stripped.toPlainString();
    }
}
