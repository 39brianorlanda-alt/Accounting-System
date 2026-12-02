package com.system.accounting.db;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;

public class DatabaseManager {
    private static final String DB_URL = "jdbc:sqlite:accounting.db";

    public static Connection getConnection() throws SQLException {
        Connection conn = DriverManager.getConnection(DB_URL);
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("PRAGMA foreign_keys = ON;");
        }
        return conn;
    }

    public static void initializeDatabase() {
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            // Accounts Table
            stmt.execute("""
                        CREATE TABLE IF NOT EXISTS accounts (
                            id INTEGER PRIMARY KEY AUTOINCREMENT,
                            account_number TEXT UNIQUE NOT NULL,
                            account_name TEXT NOT NULL,
                            account_type TEXT NOT NULL,
                            balance DECIMAL(15,2) DEFAULT 0.00
                        );
                    """);

            // Transactions Table
            stmt.execute("""
                        CREATE TABLE IF NOT EXISTS transactions (
                            id INTEGER PRIMARY KEY AUTOINCREMENT,
                            entry_date TEXT NOT NULL,
                            description TEXT NOT NULL
                        );
                    """);

            // Transaction Lines Table
            stmt.execute("""
                        CREATE TABLE IF NOT EXISTS transaction_lines (
                            id INTEGER PRIMARY KEY AUTOINCREMENT,
                            transaction_id INTEGER NOT NULL,
                            account_id INTEGER NOT NULL,
                            type TEXT NOT NULL,
                            amount DECIMAL(15,2) NOT NULL,
                            FOREIGN KEY (transaction_id) REFERENCES transactions(id) ON DELETE CASCADE,
                            FOREIGN KEY (account_id) REFERENCES accounts(id)
                        );
                    """);

            seedDefaultAccounts(conn);
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private static void seedDefaultAccounts(Connection conn) throws SQLException {
        String sql = """
                    INSERT OR IGNORE INTO accounts (account_number, account_name, account_type, balance) VALUES
                    ('1010', 'Cash', 'ASSET', 0.00),
                    ('1020', 'Accounts Receivable', 'ASSET', 0.00),
                    ('2010', 'Accounts Payable', 'LIABILITY', 0.00),
                    ('3010', 'Owner Equity', 'EQUITY', 0.00),
                    ('4010', 'Service Revenue', 'REVENUE', 0.00),
                    ('5010', 'Rent Expense', 'EXPENSE', 0.00),
                    ('5020', 'Utilities Expense', 'EXPENSE', 0.00);
                """;
        try (Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        }
    }

    /**
     * Wipes corrupted/old transaction rows, resets balances to 0.00,
     * ensures default accounts exist, and seeds 5 balanced double-entry
     * transactions.
     */
    public static boolean resetAndSeedSampleData() {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try (Statement stmt = conn.createStatement()) {
                stmt.execute("DELETE FROM transaction_lines;");
                stmt.execute("DELETE FROM transactions;");
                stmt.execute("DELETE FROM sqlite_sequence WHERE name IN ('transactions', 'transaction_lines');");
                stmt.execute("UPDATE accounts SET balance = 0.00;");
                seedDefaultAccounts(conn);
            }

            LocalDate today = LocalDate.now();
            postSeedTx(conn, today.minusDays(4), "Initial Owner Capital Investment", "1010", "3010",
                    new BigDecimal("10000.00"));
            postSeedTx(conn, today.minusDays(3), "Client Web Development Service (Cash)", "1010", "4010",
                    new BigDecimal("3500.00"));
            postSeedTx(conn, today.minusDays(2), "Consulting Service Billed on Account", "1020", "4010",
                    new BigDecimal("2000.00"));
            postSeedTx(conn, today.minusDays(1), "Partial Invoice Payment Collected", "1010", "1020",
                    new BigDecimal("1200.00"));
            postSeedTx(conn, today, "Monthly Office Rent Payment", "5010", "1010", new BigDecimal("1500.00"));

            conn.commit();
            return true;
        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    private static void postSeedTx(Connection conn, LocalDate date, String desc,
            String debitAccNum, String creditAccNum, BigDecimal amount) throws SQLException {
        int debitId = getAccountIdByNumber(conn, debitAccNum);
        int creditId = getAccountIdByNumber(conn, creditAccNum);

        int txId;
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO transactions (entry_date, description) VALUES (?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, date.toString());
            ps.setString(2, desc);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (!rs.next()) {
                    throw new SQLException("Failed to retrieve generated transaction ID.");
                }
                txId = rs.getInt(1);
            }
        }

        try (PreparedStatement psLine = conn.prepareStatement(
                "INSERT INTO transaction_lines (transaction_id, account_id, type, amount) VALUES (?, ?, ?, ?)")) {
            psLine.setInt(1, txId);
            psLine.setInt(2, debitId);
            psLine.setString(3, "DEBIT");
            psLine.setBigDecimal(4, amount);
            psLine.executeUpdate();

            psLine.setInt(1, txId);
            psLine.setInt(2, creditId);
            psLine.setString(3, "CREDIT");
            psLine.setBigDecimal(4, amount);
            psLine.executeUpdate();
        }

        applyBalanceChange(conn, debitId, "DEBIT", amount);
        applyBalanceChange(conn, creditId, "CREDIT", amount);
    }

    private static int getAccountIdByNumber(Connection conn, String accountNumber) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM accounts WHERE account_number = ?")) {
            ps.setString(1, accountNumber);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("id");
                }
            }
        }
        throw new SQLException("Account not found: " + accountNumber);
    }

    private static void applyBalanceChange(Connection conn, int accountId, String entryType, BigDecimal amount)
            throws SQLException {
        String sql = """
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
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, entryType);
            ps.setBigDecimal(2, amount);
            ps.setBigDecimal(3, amount);
            ps.setString(4, entryType);
            ps.setBigDecimal(5, amount);
            ps.setBigDecimal(6, amount);
            ps.setInt(7, accountId);
            ps.executeUpdate();
        }
    }
}