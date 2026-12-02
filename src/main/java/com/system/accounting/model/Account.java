package com.system.accounting.model;

import java.math.BigDecimal;

public class Account {
    private int id;
    private String accountNumber;
    private String accountName;
    private String accountType; // ASSET, LIABILITY, EQUITY, REVENUE, EXPENSE
    private BigDecimal balance;

    // 1. Added empty default constructor for database mapping and reflection
    public Account() {
        this.balance = BigDecimal.ZERO;
    }

    public Account(int id, String accountNumber, String accountName, String accountType, BigDecimal balance) {
        this.id = id;
        this.accountNumber = accountNumber;
        this.accountName = accountName;
        this.accountType = accountType;
        this.balance = balance != null ? balance : BigDecimal.ZERO;
    }

    public Account(String accountNumber, String accountName, String accountType) {
        this(0, accountNumber, accountName, accountType, BigDecimal.ZERO);
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public void setAccountNumber(String accountNumber) {
        this.accountNumber = accountNumber;
    }

    public String getAccountName() {
        return accountName;
    }

    public void setAccountName(String accountName) {
        this.accountName = accountName;
    }

    public String getAccountType() {
        return accountType;
    }

    public void setAccountType(String accountType) {
        this.accountType = accountType;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public void setBalance(BigDecimal balance) {
        this.balance = balance;
    }

    @Override
    public String toString() {
        return accountNumber + " - " + accountName;
    }
}