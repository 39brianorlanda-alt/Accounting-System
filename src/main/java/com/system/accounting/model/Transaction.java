package com.system.accounting.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class Transaction {
    private int id;
    private LocalDate date;
    private String description;
    private List<TransactionLine> lines;

    // Default empty constructor for database mapping
    public Transaction() {
        this.lines = new ArrayList<>();
    }

    public Transaction(int id, LocalDate date, String description) {
        this.id = id;
        this.date = date;
        this.description = description;
        this.lines = new ArrayList<>();
    }

    public Transaction(LocalDate date, String description) {
        this(0, date, description);
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public List<TransactionLine> getLines() {
        return lines;
    }

    // Added setter for populating lines from the database query
    public void setLines(List<TransactionLine> lines) {
        this.lines = lines != null ? lines : new ArrayList<>();
    }

    public void addLine(TransactionLine line) {
        this.lines.add(line);
    }

    // Double-Entry Balance Validation: Total Debits must equal Total Credits
    public boolean isBalanced() {
        BigDecimal totalDebit = BigDecimal.ZERO;
        BigDecimal totalCredit = BigDecimal.ZERO;

        for (TransactionLine line : lines) {
            if ("DEBIT".equalsIgnoreCase(line.getType())) {
                totalDebit = totalDebit.add(line.getAmount());
            } else if ("CREDIT".equalsIgnoreCase(line.getType())) {
                totalCredit = totalCredit.add(line.getAmount());
            }
        }
        return totalDebit.compareTo(totalCredit) == 0 && totalDebit.compareTo(BigDecimal.ZERO) > 0;
    }
}