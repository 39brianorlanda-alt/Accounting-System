package com.system.accounting.service;

import com.system.accounting.db.DatabaseManager;
import com.system.accounting.model.Account;
import com.system.accounting.model.LedgerEntry;
import com.system.accounting.model.Transaction;
import com.system.accounting.model.TransactionLine;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.*;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AccountingService {

    private static final Pattern REVERSAL_PATTERN = Pattern.compile("^Reversal of Tx #(\\d+)\\b",
            Pattern.CASE_INSENSITIVE);

    public static String formatCurrency(BigDecimal value) {
        BigDecimal safe = (value != null ? value : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        NumberFormat nf = NumberFormat.getCurrencyInstance(Locale.US);
        return nf.format(safe);
    }

    public static Integer extractReversedTransactionId(Transaction tx) {
        if (tx == null || tx.getDescription() == null) {
            return null;
        }
        Matcher matcher = REVERSAL_PATTERN.matcher(tx.getDescription().trim());
        if (matcher.find()) {
            try {
                return Integer.parseInt(matcher.group(1));
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    public static Set<Integer> findReversedTransactionIds(List<Transaction> transactions) {
        Set<Integer> reversedIds = new HashSet<>();
        if (transactions == null) {
            return reversedIds;
        }
        for (Transaction tx : transactions) {
            Integer origId = extractReversedTransactionId(tx);
            if (origId != null) {
                reversedIds.add(origId);
            }
        }
        return reversedIds;
    }

    public List<Account> getAllAccounts() {
        List<Account> accounts = new ArrayList<>();
        String sql = """
                    SELECT id, account_number, account_name, account_type, balance
                    FROM accounts
                    ORDER BY CAST(account_number AS INTEGER) ASC, account_number ASC
                """;

        try (Connection conn = DatabaseManager.getConnection();
                Statement stmt = conn.createStatement();
                ResultSet rs = stmt.executeQuery(sql)) {

            while (rs.next()) {
                BigDecimal bal = rs.getBigDecimal("balance");
                accounts.add(new Account(
                        rs.getInt("id"),
                        rs.getString("account_number"),
                        rs.getString("account_name"),
                        rs.getString("account_type"),
                        bal != null ? bal.setScale(2, RoundingMode.HALF_UP)
                                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return accounts;
    }

    public Account getAccountById(int id) {
        String sql = "SELECT id, account_number, account_name, account_type, balance FROM accounts WHERE id = ?";
        try (Connection conn = DatabaseManager.getConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, id);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    BigDecimal bal = rs.getBigDecimal("balance");
                    return new Account(
                            rs.getInt("id"),
                            rs.getString("account_number"),
                            rs.getString("account_name"),
                            rs.getString("account_type"),
                            bal != null ? bal.setScale(2, RoundingMode.HALF_UP)
                                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return null;
    }

    public boolean accountNumberExists(String accountNumber) {
        return accountNumberExistsExcludingId(accountNumber, -1);
    }

    public boolean accountNumberExistsExcludingId(String accountNumber, int excludeId) {
        if (accountNumber == null) {
            return false;
        }
        String sql = "SELECT 1 FROM accounts WHERE account_number = ? AND id <> ? LIMIT 1";
        try (Connection conn = DatabaseManager.getConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, accountNumber.trim());
            pstmt.setInt(2, excludeId);
            try (ResultSet rs = pstmt.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    public String addAccount(String number, String name, String type) {
        TransactionValidator.ValidationResult fieldCheck = TransactionValidator.validateAccountFields(number, name,
                type);
        if (!fieldCheck.isValid()) {
            return fieldCheck.getMessage().replace("Error: ", "");
        }

        String cleanNum = number.trim();
        String cleanName = name.trim();
        String cleanType = type.trim().toUpperCase();

        if (accountNumberExists(cleanNum)) {
            return "Account number '" + cleanNum + "' already exists. Choose a unique number.";
        }

        String sql = "INSERT INTO accounts (account_number, account_name, account_type, balance) VALUES (?, ?, ?, 0.00)";
        try (Connection conn = DatabaseManager.getConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, cleanNum);
            pstmt.setString(2, cleanName);
            pstmt.setString(3, cleanType);
            pstmt.executeUpdate();
            return null;
        } catch (SQLException e) {
            e.printStackTrace();
            return "Database error while adding account: " + e.getMessage();
        }
    }

    public String updateAccount(int accountId, String number, String name, String type) {
        TransactionValidator.ValidationResult fieldCheck = TransactionValidator.validateAccountFields(number, name,
                type);
        if (!fieldCheck.isValid()) {
            return fieldCheck.getMessage().replace("Error: ", "");
        }

        String cleanNum = number.trim();
        String cleanName = name.trim();
        String cleanType = type.trim().toUpperCase();

        if (accountNumberExistsExcludingId(cleanNum, accountId)) {
            return "Account number '" + cleanNum + "' is already used by another account.";
        }

        String updateSql = "UPDATE accounts SET account_number = ?, account_name = ?, account_type = ? WHERE id = ?";
        try (Connection conn = DatabaseManager.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement pstmt = conn.prepareStatement(updateSql)) {
                pstmt.setString(1, cleanNum);
                pstmt.setString(2, cleanName);
                pstmt.setString(3, cleanType);
                pstmt.setInt(4, accountId);
                int updated = pstmt.executeUpdate();
                if (updated == 0) {
                    conn.rollback();
                    return "Account could not be found.";
                }
            }
            conn.commit();
            reconcileAccountBalances();
            return null;
        } catch (SQLException e) {
            e.printStackTrace();
            return "Database error while updating account: " + e.getMessage();
        }
    }

    public String deleteAccountSafely(int accountId) {
        String checkUsageSql = "SELECT COUNT(*) FROM transaction_lines WHERE account_id = ?";
        String deleteSql = "DELETE FROM accounts WHERE id = ?";

        try (Connection conn = DatabaseManager.getConnection()) {
            try (PreparedStatement checkStmt = conn.prepareStatement(checkUsageSql)) {
                checkStmt.setInt(1, accountId);
                try (ResultSet rs = checkStmt.executeQuery()) {
                    if (rs.next() && rs.getInt(1) > 0) {
                        int count = rs.getInt(1);
                        return "Cannot delete this account because it is referenced by " + count
                                + " journal entry line(s).";
                    }
                }
            }

            try (PreparedStatement delStmt = conn.prepareStatement(deleteSql)) {
                delStmt.setInt(1, accountId);
                int rows = delStmt.executeUpdate();
                return rows > 0 ? null : "Account could not be found.";
            }
        } catch (SQLException e) {
            e.printStackTrace();
            return "Database error while deleting account: " + e.getMessage();
        }
    }

    public boolean saveTransaction(Transaction transaction) {
        TransactionValidator.ValidationResult validation = TransactionValidator.validateTransaction(transaction);
        if (!validation.isValid()) {
            return false;
        }

        String insertTxSql = "INSERT INTO transactions (entry_date, description) VALUES (?, ?)";
        String insertLineSql = "INSERT INTO transaction_lines (transaction_id, account_id, type, amount) VALUES (?, ?, ?, ?)";
        String updateBalanceSql = """
                    UPDATE accounts
                    SET balance = ROUND(
                        CASE
                            WHEN account_type IN ('ASSET', 'EXPENSE') THEN
                                CASE WHEN ? = 'DEBIT' THEN balance + ? ELSE balance - ? END
                            ELSE
                                CASE WHEN ? = 'CREDIT' THEN balance + ? ELSE balance - ? END
                        END, 2)
                    WHERE id = ?;
                """;

        Connection conn = null;
        try {
            conn = DatabaseManager.getConnection();
            conn.setAutoCommit(false);

            int transactionId;
            try (PreparedStatement pstmtTx = conn.prepareStatement(insertTxSql, Statement.RETURN_GENERATED_KEYS)) {
                pstmtTx.setString(1, transaction.getDate().toString());
                pstmtTx.setString(2, transaction.getDescription().trim());
                pstmtTx.executeUpdate();

                try (ResultSet rs = pstmtTx.getGeneratedKeys()) {
                    if (rs.next()) {
                        transactionId = rs.getInt(1);
                    } else {
                        throw new SQLException("Failed to retrieve transaction ID.");
                    }
                }
            }

            try (PreparedStatement pstmtLine = conn.prepareStatement(insertLineSql);
                    PreparedStatement pstmtBal = conn.prepareStatement(updateBalanceSql)) {

                for (TransactionLine line : transaction.getLines()) {
                    BigDecimal scaledAmount = line.getAmount().setScale(2, RoundingMode.HALF_UP);
                    String normalizedType = line.getType().trim().toUpperCase();

                    pstmtLine.setInt(1, transactionId);
                    pstmtLine.setInt(2, line.getAccountId());
                    pstmtLine.setString(3, normalizedType);
                    pstmtLine.setBigDecimal(4, scaledAmount);
                    pstmtLine.executeUpdate();

                    pstmtBal.setString(1, normalizedType);
                    pstmtBal.setBigDecimal(2, scaledAmount);
                    pstmtBal.setBigDecimal(3, scaledAmount);
                    pstmtBal.setString(4, normalizedType);
                    pstmtBal.setBigDecimal(5, scaledAmount);
                    pstmtBal.setBigDecimal(6, scaledAmount);
                    pstmtBal.setInt(7, line.getAccountId());
                    pstmtBal.executeUpdate();
                }
            }

            conn.commit();
            return true;
        } catch (SQLException e) {
            if (conn != null) {
                try {
                    conn.rollback();
                } catch (SQLException ex) {
                    ex.printStackTrace();
                }
            }
            e.printStackTrace();
            return false;
        } finally {
            if (conn != null) {
                try {
                    conn.setAutoCommit(true);
                    conn.close();
                } catch (SQLException e) {
                    e.printStackTrace();
                }
            }
        }
    }

    public boolean reverseTransaction(int originalTransactionId) {
        String fetchTxSql = "SELECT id, entry_date, description FROM transactions WHERE id = ?";
        String fetchLinesSql = "SELECT account_id, type, amount FROM transaction_lines WHERE transaction_id = ? ORDER BY id ASC";

        try (Connection conn = DatabaseManager.getConnection()) {
            String originalDesc = null;
            try (PreparedStatement psTx = conn.prepareStatement(fetchTxSql)) {
                psTx.setInt(1, originalTransactionId);
                try (ResultSet rs = psTx.executeQuery()) {
                    if (rs.next()) {
                        originalDesc = rs.getString("description");
                    } else {
                        return false;
                    }
                }
            }

            Transaction reversalTx = new Transaction(
                    LocalDate.now(),
                    "Reversal of Tx #" + originalTransactionId + " (" + originalDesc + ")");

            try (PreparedStatement psLines = conn.prepareStatement(fetchLinesSql)) {
                psLines.setInt(1, originalTransactionId);
                try (ResultSet rs = psLines.executeQuery()) {
                    while (rs.next()) {
                        int accId = rs.getInt("account_id");
                        String origType = rs.getString("type");
                        BigDecimal amt = rs.getBigDecimal("amount");
                        String oppositeType = "DEBIT".equalsIgnoreCase(origType) ? "CREDIT" : "DEBIT";
                        reversalTx.addLine(new TransactionLine(accId, oppositeType, amt));
                    }
                }
            }

            return saveTransaction(reversalTx);
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    public String closePeriodNetIncomeToEquity(LocalDate closingDate) {
        LocalDate effectiveDate = closingDate != null ? closingDate : LocalDate.now();
        List<Account> accounts = getAllAccounts();

        Account equityAccount = accounts.stream()
                .filter(a -> "EQUITY".equalsIgnoreCase(a.getAccountType()))
                .findFirst()
                .orElse(null);

        if (equityAccount == null) {
            return "Error: No EQUITY account exists to receive closed Net Income.";
        }

        Transaction closingTx = new Transaction(
                effectiveDate,
                "Period Closing Entry — Net Income to " + equityAccount.getAccountName());

        BigDecimal totalRevenueClosed = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalExpenseClosed = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (Account acc : accounts) {
            BigDecimal bal = acc.getBalance() != null ? acc.getBalance().setScale(2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;
            if (bal.compareTo(BigDecimal.ZERO) == 0) {
                continue;
            }
            if ("REVENUE".equalsIgnoreCase(acc.getAccountType())) {
                // Revenue has normal CREDIT balance; debiting closes it to zero
                closingTx.addLine(new TransactionLine(acc.getId(), "DEBIT", bal.abs()));
                totalRevenueClosed = totalRevenueClosed.add(bal.abs());
            } else if ("EXPENSE".equalsIgnoreCase(acc.getAccountType())) {
                // Expense has normal DEBIT balance; crediting closes it to zero
                closingTx.addLine(new TransactionLine(acc.getId(), "CREDIT", bal.abs()));
                totalExpenseClosed = totalExpenseClosed.add(bal.abs());
            }
        }

        BigDecimal netIncome = totalRevenueClosed.subtract(totalExpenseClosed).setScale(2, RoundingMode.HALF_UP);
        if (netIncome.compareTo(BigDecimal.ZERO) == 0 && closingTx.getLines().isEmpty()) {
            return "No active Revenue or Expense balances to close.";
        }

        if (netIncome.compareTo(BigDecimal.ZERO) > 0) {
            closingTx.addLine(new TransactionLine(equityAccount.getId(), "CREDIT", netIncome));
        } else if (netIncome.compareTo(BigDecimal.ZERO) < 0) {
            closingTx.addLine(new TransactionLine(equityAccount.getId(), "DEBIT", netIncome.abs()));
        }

        TransactionValidator.ValidationResult check = TransactionValidator.validateTransaction(closingTx);
        if (!check.isValid()) {
            return check.getMessage();
        }

        boolean saved = saveTransaction(closingTx);
        if (!saved) {
            return "Error: Failed to post period closing entry.";
        }
        return null;
    }

    public boolean reconcileAccountBalances() {
        String accountsSql = "SELECT id, account_type FROM accounts";
        String sumSql = """
                    SELECT
                        COALESCE(SUM(CASE WHEN UPPER(type) = 'DEBIT' THEN amount ELSE 0 END), 0) AS debits,
                        COALESCE(SUM(CASE WHEN UPPER(type) = 'CREDIT' THEN amount ELSE 0 END), 0) AS credits
                    FROM transaction_lines
                    WHERE account_id = ?
                """;
        String updateSql = "UPDATE accounts SET balance = ? WHERE id = ?";

        Connection conn = null;
        try {
            conn = DatabaseManager.getConnection();
            conn.setAutoCommit(false);

            List<int[]> accountMeta = new ArrayList<>();
            List<String> accountTypes = new ArrayList<>();

            try (Statement stmt = conn.createStatement();
                    ResultSet rs = stmt.executeQuery(accountsSql)) {
                while (rs.next()) {
                    accountMeta.add(new int[] { rs.getInt("id") });
                    accountTypes.add(rs.getString("account_type"));
                }
            }

            try (PreparedStatement sumStmt = conn.prepareStatement(sumSql);
                    PreparedStatement updStmt = conn.prepareStatement(updateSql)) {
                for (int i = 0; i < accountMeta.size(); i++) {
                    int accId = accountMeta.get(i)[0];
                    String accType = accountTypes.get(i);
                    String normal = TransactionValidator.getNormalBalanceForType(accType);

                    BigDecimal debits = BigDecimal.ZERO;
                    BigDecimal credits = BigDecimal.ZERO;
                    sumStmt.setInt(1, accId);
                    try (ResultSet rs = sumStmt.executeQuery()) {
                        if (rs.next()) {
                            debits = rs.getBigDecimal("debits") != null ? rs.getBigDecimal("debits") : BigDecimal.ZERO;
                            credits = rs.getBigDecimal("credits") != null ? rs.getBigDecimal("credits")
                                    : BigDecimal.ZERO;
                        }
                    }

                    BigDecimal recomputed = "DEBIT".equals(normal)
                            ? debits.subtract(credits).setScale(2, RoundingMode.HALF_UP)
                            : credits.subtract(debits).setScale(2, RoundingMode.HALF_UP);

                    updStmt.setBigDecimal(1, recomputed);
                    updStmt.setInt(2, accId);
                    updStmt.executeUpdate();
                }
            }

            conn.commit();
            return true;
        } catch (SQLException e) {
            if (conn != null) {
                try {
                    conn.rollback();
                } catch (SQLException ex) {
                    ex.printStackTrace();
                }
            }
            e.printStackTrace();
            return false;
        } finally {
            if (conn != null) {
                try {
                    conn.setAutoCommit(true);
                    conn.close();
                } catch (SQLException e) {
                    e.printStackTrace();
                }
            }
        }
    }

    public List<Transaction> getAllTransactions() {
        List<Transaction> transactions = new ArrayList<>();
        String txSql = "SELECT id, entry_date, description FROM transactions ORDER BY entry_date DESC, id DESC";
        String lineSql = """
                    SELECT tl.id, tl.account_id, a.account_number, a.account_name, tl.type, tl.amount
                    FROM transaction_lines tl
                    JOIN accounts a ON tl.account_id = a.id
                    WHERE tl.transaction_id = ?
                    ORDER BY CASE WHEN tl.type = 'DEBIT' THEN 0 ELSE 1 END, tl.id ASC
                """;

        try (Connection conn = DatabaseManager.getConnection();
                Statement stmt = conn.createStatement();
                ResultSet rs = stmt.executeQuery(txSql);
                PreparedStatement pstmtLine = conn.prepareStatement(lineSql)) {

            while (rs.next()) {
                int txId = rs.getInt("id");
                Transaction tx = new Transaction(
                        txId,
                        LocalDate.parse(rs.getString("entry_date")),
                        rs.getString("description"));

                pstmtLine.setInt(1, txId);
                try (ResultSet lineRs = pstmtLine.executeQuery()) {
                    while (lineRs.next()) {
                        BigDecimal amt = lineRs.getBigDecimal("amount");
                        String displayName = lineRs.getString("account_number") + " - "
                                + lineRs.getString("account_name");
                        TransactionLine line = new TransactionLine(
                                lineRs.getInt("id"),
                                txId,
                                lineRs.getInt("account_id"),
                                displayName,
                                lineRs.getString("type"),
                                amt != null ? amt.setScale(2, RoundingMode.HALF_UP)
                                        : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
                        tx.addLine(line);
                    }
                }
                transactions.add(tx);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return transactions;
    }

    public List<LedgerEntry> getLedgerEntriesForAccount(int accountId) {
        List<LedgerEntry> entries = new ArrayList<>();
        Account acc = getAccountById(accountId);
        String normal = acc != null ? TransactionValidator.getNormalBalanceForType(acc.getAccountType()) : "DEBIT";

        String sql = """
                    SELECT t.id AS tx_id, t.entry_date, t.description, l.type, l.amount
                    FROM transaction_lines l
                    JOIN transactions t ON l.transaction_id = t.id
                    WHERE l.account_id = ?
                    ORDER BY t.entry_date ASC, t.id ASC, l.id ASC
                """;

        BigDecimal running = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        try (Connection conn = DatabaseManager.getConnection();
                PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, accountId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    int txId = rs.getInt("tx_id");
                    LocalDate date = LocalDate.parse(rs.getString("entry_date"));
                    String desc = rs.getString("description");
                    String type = rs.getString("type").trim().toUpperCase();
                    BigDecimal amount = rs.getBigDecimal("amount").setScale(2, RoundingMode.HALF_UP);

                    if ("DEBIT".equals(normal)) {
                        running = "DEBIT".equals(type) ? running.add(amount) : running.subtract(amount);
                    } else {
                        running = "CREDIT".equals(type) ? running.add(amount) : running.subtract(amount);
                    }
                    running = running.setScale(2, RoundingMode.HALF_UP);

                    entries.add(new LedgerEntry(txId, date, desc, type, amount, running));
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return entries;
    }

    public List<String> getLedgerLinesForAccount(int accountId) {
        List<String> lines = new ArrayList<>();
        for (LedgerEntry entry : getLedgerEntriesForAccount(accountId)) {
            lines.add(String.format("%-11s | %-44s | %-6s | %13s | %15s",
                    entry.getDate(),
                    entry.getDescription(),
                    entry.getType(),
                    formatCurrency(entry.getAmount()),
                    formatCurrency(entry.getRunningBalance())));
        }
        return lines;
    }
}