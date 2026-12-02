package com.system.accounting.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

public class LedgerEntry {
    private final int transactionId;
    private final LocalDate date;
    private final String description;
    private final String type; // "DEBIT" or "CREDIT"
    private final BigDecimal amount;
    private final BigDecimal runningBalance;

    public LedgerEntry(int transactionId, LocalDate date, String description, String type,
            BigDecimal amount, BigDecimal runningBalance) {
        this.transactionId = transactionId;
        this.date = date;
        this.description = description != null ? description : "";
        this.type = type != null ? type.toUpperCase() : "";
        this.amount = (amount != null ? amount : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        this.runningBalance = (runningBalance != null ? runningBalance : BigDecimal.ZERO).setScale(2,
                RoundingMode.HALF_UP);
    }

    public int getTransactionId() {
        return transactionId;
    }

    public LocalDate getDate() {
        return date;
    }

    public String getDescription() {
        return description;
    }

    public String getType() {
        return type;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getRunningBalance() {
        return runningBalance;
    }
}