package com.system.accounting.service;

import com.system.accounting.model.Account;
import com.system.accounting.model.Transaction;
import com.system.accounting.model.TransactionLine;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

public class TransactionValidator {

    public static class ValidationResult {
        private final boolean valid;
        private final String message;
        private final BigDecimal parsedAmount;

        private ValidationResult(boolean valid, String message, BigDecimal parsedAmount) {
            this.valid = valid;
            this.message = message;
            this.parsedAmount = parsedAmount;
        }

        public static ValidationResult success(BigDecimal amount) {
            return new ValidationResult(true, null, amount);
        }

        public static ValidationResult error(String message) {
            return new ValidationResult(false, message, null);
        }

        public boolean isValid() {
            return valid;
        }

        public String getMessage() {
            return message;
        }

        public BigDecimal getParsedAmount() {
            return parsedAmount;
        }
    }

    public static ValidationResult validateAccountFields(String accountNumber, String accountName, String accountType) {
        String cleanNum = accountNumber != null ? accountNumber.trim() : "";
        String cleanName = accountName != null ? accountName.trim() : "";
        String cleanType = accountType != null ? accountType.trim().toUpperCase() : "";

        if (cleanNum.isEmpty()) {
            return ValidationResult.error("Error: Please enter an account number.");
        }
        if (cleanName.isEmpty()) {
            return ValidationResult.error("Error: Please enter an account name.");
        }
        if (cleanType.isEmpty()) {
            return ValidationResult.error("Error: Please select a valid account type.");
        }
        return ValidationResult.success(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
    }

    public static ValidationResult validateNewSimpleEntry(
            LocalDate date,
            String description,
            Account debitAccount,
            Account creditAccount,
            String rawAmountInput) {

        if (date == null) {
            return ValidationResult.error("Error: Please select a valid transaction date.");
        }

        String cleanDesc = description != null ? description.trim() : "";
        if (cleanDesc.isEmpty()) {
            return ValidationResult.error("Error: Please enter a transaction description or memo.");
        }

        if (debitAccount == null || creditAccount == null) {
            return ValidationResult.error("Error: Please select both a Debit account and a Credit account.");
        }

        if (debitAccount.getId() == creditAccount.getId()) {
            return ValidationResult.error("Error: Debit and Credit accounts cannot be the same account.");
        }

        ValidationResult amountResult = parsePositiveAmount(rawAmountInput);
        if (!amountResult.isValid()) {
            return amountResult;
        }

        Transaction candidate = new Transaction(date, cleanDesc);
        candidate.addLine(new TransactionLine(debitAccount.getId(), "DEBIT", amountResult.getParsedAmount()));
        candidate.addLine(new TransactionLine(creditAccount.getId(), "CREDIT", amountResult.getParsedAmount()));

        ValidationResult txResult = validateTransaction(candidate);
        if (!txResult.isValid()) {
            return txResult;
        }

        return ValidationResult.success(amountResult.getParsedAmount());
    }

    public static ValidationResult parsePositiveAmount(String rawAmountInput) {
        if (rawAmountInput == null) {
            return ValidationResult.error("Error: Please enter a transaction amount.");
        }

        String normalized = rawAmountInput.replace("$", "").replace(",", "").trim();
        if (normalized.isEmpty()) {
            return ValidationResult.error("Error: Please enter a transaction amount.");
        }

        if (!normalized.matches("^[+-]?(\\d+(\\.\\d{1,4})?|\\.\\d{1,4})$")) {
            return ValidationResult.error("Error: Please enter a valid number (for example: 250.00).");
        }

        try {
            BigDecimal amount = new BigDecimal(normalized).setScale(2, RoundingMode.HALF_UP);
            if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                return ValidationResult.error("Error: Amount must be greater than $0.00.");
            }
            return ValidationResult.success(amount);
        } catch (NumberFormatException ex) {
            return ValidationResult.error("Error: Please enter a valid number (for example: 250.00).");
        }
    }

    public static ValidationResult validateTransaction(Transaction transaction) {
        if (transaction == null) {
            return ValidationResult.error("Error: Transaction cannot be null.");
        }
        if (transaction.getDate() == null) {
            return ValidationResult.error("Error: Transaction date is required.");
        }
        if (transaction.getDescription() == null || transaction.getDescription().isBlank()) {
            return ValidationResult.error("Error: Transaction description is required.");
        }
        if (transaction.getLines() == null || transaction.getLines().size() < 2) {
            return ValidationResult.error("Error: A balanced transaction requires at least two journal lines.");
        }

        BigDecimal totalDebit = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalCredit = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        int debitCount = 0;
        int creditCount = 0;

        for (TransactionLine line : transaction.getLines()) {
            if (line == null || line.getAccountId() <= 0) {
                return ValidationResult.error("Error: Every journal line must reference a valid account.");
            }
            if (line.getAmount() == null || line.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
                return ValidationResult.error("Error: Every journal line amount must be greater than $0.00.");
            }

            BigDecimal lineAmt = line.getAmount().setScale(2, RoundingMode.HALF_UP);
            String type = line.getType() != null ? line.getType().trim().toUpperCase() : "";

            if ("DEBIT".equals(type)) {
                totalDebit = totalDebit.add(lineAmt);
                debitCount++;
            } else if ("CREDIT".equals(type)) {
                totalCredit = totalCredit.add(lineAmt);
                creditCount++;
            } else {
                return ValidationResult.error("Error: Journal line type must be DEBIT or CREDIT.");
            }
        }

        if (debitCount == 0 || creditCount == 0) {
            return ValidationResult.error("Error: Transaction must include at least one DEBIT and one CREDIT line.");
        }
        if (totalDebit.compareTo(BigDecimal.ZERO) <= 0) {
            return ValidationResult.error("Error: Transaction total must be greater than $0.00.");
        }
        if (totalDebit.compareTo(totalCredit) != 0) {
            return ValidationResult.error(
                    "Error: Unbalanced entry! Debits (" + AccountingService.formatCurrency(totalDebit)
                            + ") do not equal Credits (" + AccountingService.formatCurrency(totalCredit) + ").");
        }

        return ValidationResult.success(totalDebit);
    }

    public static String getNormalBalanceForType(String accountType) {
        if (accountType == null) {
            return "DEBIT";
        }
        return switch (accountType.trim().toUpperCase()) {
            case "ASSET", "EXPENSE" -> "DEBIT";
            case "LIABILITY", "EQUITY", "REVENUE" -> "CREDIT";
            default -> "DEBIT";
        };
    }

    public static String describeEntryEffect(Account account, String entryType) {
        if (account == null || entryType == null) {
            return "";
        }
        String normal = getNormalBalanceForType(account.getAccountType());
        boolean increases = normal.equalsIgnoreCase(entryType);
        String directionWord = increases ? "INCREASES" : "DECREASES";
        return String.format("[%s] %s — Normal: %s | Posting %s %s %s",
                account.getAccountNumber(),
                account.getAccountName(),
                normal,
                entryType.toUpperCase(),
                directionWord,
                account.getAccountName());
    }
}