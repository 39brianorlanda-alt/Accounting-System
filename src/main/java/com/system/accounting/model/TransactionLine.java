package com.system.accounting.model;

import java.math.BigDecimal;

public class TransactionLine {
    private int id;
    private int transactionId;
    private int accountId;
    private String accountName;
    private String type; // "DEBIT" or "CREDIT"
    private BigDecimal amount;

    // Added empty default constructor for database mapping
    public TransactionLine() {
        this.amount = BigDecimal.ZERO;
    }

    public TransactionLine(int id, int transactionId, int accountId, String accountName, String type,
            BigDecimal amount) {
        this.id = id;
        this.transactionId = transactionId;
        this.accountId = accountId;
        this.accountName = accountName;
        this.type = type;
        this.amount = amount != null ? amount : BigDecimal.ZERO;
    }

    public TransactionLine(int accountId, String type, BigDecimal amount) {
        this(0, 0, accountId, "", type, amount);
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getTransactionId() {
        return transactionId;
    }

    public void setTransactionId(int transactionId) {
        this.transactionId = transactionId;
    }

    public int getAccountId() {
        return accountId;
    }

    public void setAccountId(int accountId) {
        this.accountId = accountId;
    }

    public String getAccountName() {
        return accountName;
    }

    public void setAccountName(String accountName) {
        this.accountName = accountName;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }
}