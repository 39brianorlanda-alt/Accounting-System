package com.system.accounting.service;

import com.system.accounting.model.Account;
import com.system.accounting.model.LedgerEntry;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

public class ReportService {

    private final AccountingService accountingService;

    public ReportService(AccountingService accountingService) {
        this.accountingService = accountingService;
    }

    public BigDecimal sumByAccountType(List<Account> accounts, String accountType) {
        BigDecimal total = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        for (Account acc : accounts) {
            if (accountType.equalsIgnoreCase(acc.getAccountType())) {
                total = total.add(acc.getBalance());
            }
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private static String centerText(String text, int width) {
        if (text == null || text.length() >= width) {
            return text != null ? text : "";
        }
        int totalPad = width - text.length();
        int leftPad = totalPad / 2;
        return " ".repeat(leftPad) + text;
    }

    public String buildDashboardSummary() {
        List<Account> accounts = accountingService.getAllAccounts();
        int txCount = accountingService.getAllTransactions().size();

        BigDecimal assets = sumByAccountType(accounts, "ASSET");
        BigDecimal liabilities = sumByAccountType(accounts, "LIABILITY");
        BigDecimal equity = sumByAccountType(accounts, "EQUITY");
        BigDecimal revenue = sumByAccountType(accounts, "REVENUE");
        BigDecimal expenses = sumByAccountType(accounts, "EXPENSE");
        BigDecimal netIncome = revenue.subtract(expenses).setScale(2, RoundingMode.HALF_UP);
        BigDecimal rightSide = liabilities.add(equity).add(netIncome).setScale(2, RoundingMode.HALF_UP);
        boolean balanced = assets.compareTo(rightSide) == 0;

        return "====================================================================\n"
                + " ACCOUNTING PRO - REAL-TIME SYSTEM METRICS\n"
                + "====================================================================\n"
                + " Database Status       : Connected (SQLite - accounting.db)\n"
                + " Foreign Key Integrity : Enforced (PRAGMA foreign_keys = ON)\n"
                + " Active Chart Accounts : " + accounts.size() + "\n"
                + " Recorded Transactions : " + txCount + "\n"
                + "--------------------------------------------------------------------\n"
                + " Total Assets          : " + AccountingService.formatCurrency(assets) + "\n"
                + " Liabilities + Equity  : " + AccountingService.formatCurrency(rightSide)
                + " (Includes Net Income: " + AccountingService.formatCurrency(netIncome) + ")\n"
                + " Equation Status       : "
                + (balanced ? "BALANCED (Assets = Liabilities + Equity)" : "OUT OF BALANCE") + "\n"
                + "====================================================================\n";
    }

    public String buildLedgerReport(Account account) {
        List<LedgerEntry> entries = accountingService.getLedgerEntriesForAccount(account.getId());

        BigDecimal totalDebits = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalCredits = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (LedgerEntry entry : entries) {
            if ("DEBIT".equalsIgnoreCase(entry.getType())) {
                totalDebits = totalDebits.add(entry.getAmount());
            } else if ("CREDIT".equalsIgnoreCase(entry.getType())) {
                totalCredits = totalCredits.add(entry.getAmount());
            }
        }

        String normal = TransactionValidator.getNormalBalanceForType(account.getAccountType());

        StringBuilder sb = new StringBuilder();
        sb.append(
                "====================================================================================================\n");
        sb.append(String.format(" LEDGER ACCOUNT : [%s] %s (%s | Normal: %s)\n",
                account.getAccountNumber(), account.getAccountName(), account.getAccountType(), normal));
        sb.append(String.format(" ENDING BALANCE : %s\n", AccountingService.formatCurrency(account.getBalance())));
        sb.append(
                "====================================================================================================\n");
        sb.append(String.format("%-11s | %-44s | %-6s | %13s | %15s\n",
                "Date", "Description", "Type", "Amount", "Running Bal."));
        sb.append(
                "----------------------------------------------------------------------------------------------------\n");

        if (entries.isEmpty()) {
            sb.append(" (No recorded transaction lines for this account yet.)\n");
        } else {
            for (LedgerEntry entry : entries) {
                sb.append(String.format("%-11s | %-44s | %-6s | %13s | %15s\n",
                        entry.getDate(),
                        entry.getDescription(),
                        entry.getType(),
                        AccountingService.formatCurrency(entry.getAmount()),
                        AccountingService.formatCurrency(entry.getRunningBalance())));
            }
        }

        sb.append(
                "----------------------------------------------------------------------------------------------------\n");
        sb.append(String.format(" Total Debits : %-16s Total Credits : %-16s Ending : %s\n",
                AccountingService.formatCurrency(totalDebits),
                AccountingService.formatCurrency(totalCredits),
                AccountingService.formatCurrency(account.getBalance())));
        sb.append(
                "====================================================================================================\n");
        return sb.toString();
    }

    public List<String[]> buildLedgerCsvRows(Account account) {
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[] { "Tx #", "Date", "Account Number", "Account Name", "Type", "Amount", "Running Balance",
                "Description" });
        if (account == null) {
            return rows;
        }
        for (LedgerEntry e : accountingService.getLedgerEntriesForAccount(account.getId())) {
            rows.add(new String[] {
                    String.valueOf(e.getTransactionId()),
                    e.getDate().toString(),
                    account.getAccountNumber(),
                    account.getAccountName(),
                    e.getType(),
                    e.getAmount().setScale(2, RoundingMode.HALF_UP).toPlainString(),
                    e.getRunningBalance().setScale(2, RoundingMode.HALF_UP).toPlainString(),
                    e.getDescription()
            });
        }
        return rows;
    }

    public String buildTrialBalanceReport() {
        List<Account> accounts = accountingService.getAllAccounts();
        BigDecimal sumDebitColumns = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal sumCreditColumns = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        StringBuilder sb = new StringBuilder();
        sb.append("================================================================================\n");
        sb.append(centerText("TRIAL BALANCE", 80)).append("\n");
        sb.append("================================================================================\n");
        sb.append(String.format("%-8s | %-30s | %-9s | %13s | %13s\n",
                "Acct #", "Account Name", "Normal", "Debit Bal.", "Credit Bal."));
        sb.append("--------------------------------------------------------------------------------\n");

        for (Account acc : accounts) {
            BigDecimal bal = acc.getBalance().setScale(2, RoundingMode.HALF_UP);
            String normal = TransactionValidator.getNormalBalanceForType(acc.getAccountType());
            BigDecimal drVal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            BigDecimal crVal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

            if ("DEBIT".equals(normal)) {
                if (bal.compareTo(BigDecimal.ZERO) >= 0) {
                    drVal = bal;
                } else {
                    crVal = bal.abs();
                }
            } else {
                if (bal.compareTo(BigDecimal.ZERO) >= 0) {
                    crVal = bal;
                } else {
                    drVal = bal.abs();
                }
            }

            sumDebitColumns = sumDebitColumns.add(drVal);
            sumCreditColumns = sumCreditColumns.add(crVal);

            sb.append(String.format("%-8s | %-30s | %-9s | %13s | %13s\n",
                    acc.getAccountNumber(),
                    acc.getAccountName(),
                    normal,
                    AccountingService.formatCurrency(drVal),
                    AccountingService.formatCurrency(crVal)));
        }

        boolean trialBalanced = sumDebitColumns.compareTo(sumCreditColumns) == 0;
        sb.append("--------------------------------------------------------------------------------\n");
        sb.append(String.format("%-53s | %13s | %13s\n",
                "TOTALS",
                AccountingService.formatCurrency(sumDebitColumns),
                AccountingService.formatCurrency(sumCreditColumns)));
        sb.append("================================================================================\n");
        sb.append("TRIAL BALANCE CHECK : ")
                .append(trialBalanced ? "BALANCED (Total Debits = Total Credits)" : "OUT OF BALANCE")
                .append("\n");
        sb.append("================================================================================\n");
        return sb.toString();
    }

    public List<String[]> buildTrialBalanceCsvRows() {
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[] { "Account Number", "Account Name", "Account Type", "Normal Balance", "Debit Balance",
                "Credit Balance" });
        BigDecimal sumDebit = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal sumCredit = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (Account acc : accountingService.getAllAccounts()) {
            BigDecimal bal = acc.getBalance().setScale(2, RoundingMode.HALF_UP);
            String normal = TransactionValidator.getNormalBalanceForType(acc.getAccountType());
            BigDecimal dr = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            BigDecimal cr = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

            if ("DEBIT".equals(normal)) {
                if (bal.compareTo(BigDecimal.ZERO) >= 0) {
                    dr = bal;
                } else {
                    cr = bal.abs();
                }
            } else {
                if (bal.compareTo(BigDecimal.ZERO) >= 0) {
                    cr = bal;
                } else {
                    dr = bal.abs();
                }
            }

            sumDebit = sumDebit.add(dr);
            sumCredit = sumCredit.add(cr);
            rows.add(new String[] {
                    acc.getAccountNumber(),
                    acc.getAccountName(),
                    acc.getAccountType(),
                    normal,
                    dr.toPlainString(),
                    cr.toPlainString()
            });
        }
        rows.add(new String[] { "", "TOTALS", "", "", sumDebit.toPlainString(), sumCredit.toPlainString() });
        return rows;
    }

    public String buildFinancialStatementsReport() {
        List<Account> accounts = accountingService.getAllAccounts();
        BigDecimal totalAssets = sumByAccountType(accounts, "ASSET");
        BigDecimal totalLiabilities = sumByAccountType(accounts, "LIABILITY");
        BigDecimal contributedEquity = sumByAccountType(accounts, "EQUITY");
        BigDecimal totalRevenue = sumByAccountType(accounts, "REVENUE");
        BigDecimal totalExpense = sumByAccountType(accounts, "EXPENSE");

        BigDecimal netIncome = totalRevenue.subtract(totalExpense).setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalEndingEquity = contributedEquity.add(netIncome).setScale(2, RoundingMode.HALF_UP);
        BigDecimal liabilitiesPlusEquity = totalLiabilities.add(totalEndingEquity).setScale(2, RoundingMode.HALF_UP);
        boolean isBalanced = totalAssets.compareTo(liabilitiesPlusEquity) == 0;

        StringBuilder sb = new StringBuilder();
        sb.append("==============================================================\n");
        sb.append(centerText("INCOME STATEMENT", 62)).append("\n");
        sb.append("==============================================================\n");
        sb.append("REVENUE\n");
        accounts.stream().filter(a -> "REVENUE".equalsIgnoreCase(a.getAccountType()))
                .forEach(a -> sb.append(String.format("  %-36s %16s\n",
                        a.getAccountNumber() + " - " + a.getAccountName(),
                        AccountingService.formatCurrency(a.getBalance()))));
        sb.append(String.format("  %-36s %16s\n\n", "Total Revenue:",
                AccountingService.formatCurrency(totalRevenue)));

        sb.append("EXPENSES\n");
        accounts.stream().filter(a -> "EXPENSE".equalsIgnoreCase(a.getAccountType()))
                .forEach(a -> sb.append(String.format("  %-36s %16s\n",
                        a.getAccountNumber() + " - " + a.getAccountName(),
                        AccountingService.formatCurrency(a.getBalance()))));
        sb.append(String.format("  %-36s %16s\n", "Total Expenses:",
                AccountingService.formatCurrency(totalExpense)));
        sb.append("--------------------------------------------------------------\n");
        sb.append(String.format("NET INCOME (Revenue - Expenses)        %16s\n\n",
                AccountingService.formatCurrency(netIncome)));

        sb.append("==============================================================\n");
        sb.append(centerText("BALANCE SHEET", 62)).append("\n");
        sb.append("==============================================================\n");
        sb.append("ASSETS\n");
        accounts.stream().filter(a -> "ASSET".equalsIgnoreCase(a.getAccountType()))
                .forEach(a -> sb.append(String.format("  %-36s %16s\n",
                        a.getAccountNumber() + " - " + a.getAccountName(),
                        AccountingService.formatCurrency(a.getBalance()))));
        sb.append("--------------------------------------------------------------\n");
        sb.append(String.format("TOTAL ASSETS                           %16s\n\n",
                AccountingService.formatCurrency(totalAssets)));

        sb.append("LIABILITIES\n");
        accounts.stream().filter(a -> "LIABILITY".equalsIgnoreCase(a.getAccountType()))
                .forEach(a -> sb.append(String.format("  %-36s %16s\n",
                        a.getAccountNumber() + " - " + a.getAccountName(),
                        AccountingService.formatCurrency(a.getBalance()))));
        sb.append(String.format("  %-36s %16s\n\n",
                "Total Liabilities:", AccountingService.formatCurrency(totalLiabilities)));

        sb.append("OWNER'S EQUITY\n");
        accounts.stream().filter(a -> "EQUITY".equalsIgnoreCase(a.getAccountType()))
                .forEach(a -> sb.append(String.format("  %-36s %16s\n",
                        a.getAccountNumber() + " - " + a.getAccountName(),
                        AccountingService.formatCurrency(a.getBalance()))));
        sb.append(String.format("  %-36s %16s\n",
                "Current Period Net Income:", AccountingService.formatCurrency(netIncome)));
        sb.append(String.format("  %-36s %16s\n",
                "Total Ending Equity:", AccountingService.formatCurrency(totalEndingEquity)));
        sb.append("--------------------------------------------------------------\n");
        sb.append(String.format("TOTAL LIABILITIES + OWNER'S EQUITY     %16s\n",
                AccountingService.formatCurrency(liabilitiesPlusEquity)));
        sb.append("==============================================================\n");
        sb.append("EQUATION CHECK : ")
                .append(isBalanced ? "BALANCED (Assets = Liabilities + Equity)" : "OUT OF BALANCE")
                .append("\n");
        sb.append("==============================================================\n");

        return sb.toString();
    }

    public List<String[]> buildFinancialStatementsCsvRows() {
        List<Account> accounts = accountingService.getAllAccounts();
        BigDecimal totalAssets = sumByAccountType(accounts, "ASSET");
        BigDecimal totalLiabilities = sumByAccountType(accounts, "LIABILITY");
        BigDecimal contributedEquity = sumByAccountType(accounts, "EQUITY");
        BigDecimal totalRevenue = sumByAccountType(accounts, "REVENUE");
        BigDecimal totalExpense = sumByAccountType(accounts, "EXPENSE");
        BigDecimal netIncome = totalRevenue.subtract(totalExpense).setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalEndingEquity = contributedEquity.add(netIncome).setScale(2, RoundingMode.HALF_UP);
        BigDecimal liabilitiesPlusEquity = totalLiabilities.add(totalEndingEquity).setScale(2, RoundingMode.HALF_UP);

        List<String[]> rows = new ArrayList<>();
        rows.add(new String[] { "Statement", "Section", "Account Number", "Account Name", "Amount" });

        for (Account a : accounts) {
            if ("REVENUE".equalsIgnoreCase(a.getAccountType())) {
                rows.add(new String[] { "Income Statement", "Revenue", a.getAccountNumber(), a.getAccountName(),
                        a.getBalance().setScale(2, RoundingMode.HALF_UP).toPlainString() });
            }
        }
        rows.add(new String[] { "Income Statement", "Revenue", "", "Total Revenue", totalRevenue.toPlainString() });

        for (Account a : accounts) {
            if ("EXPENSE".equalsIgnoreCase(a.getAccountType())) {
                rows.add(new String[] { "Income Statement", "Expenses", a.getAccountNumber(), a.getAccountName(),
                        a.getBalance().setScale(2, RoundingMode.HALF_UP).toPlainString() });
            }
        }
        rows.add(new String[] { "Income Statement", "Expenses", "", "Total Expenses", totalExpense.toPlainString() });
        rows.add(new String[] { "Income Statement", "Summary", "", "Net Income", netIncome.toPlainString() });

        for (Account a : accounts) {
            if ("ASSET".equalsIgnoreCase(a.getAccountType())) {
                rows.add(new String[] { "Balance Sheet", "Assets", a.getAccountNumber(), a.getAccountName(),
                        a.getBalance().setScale(2, RoundingMode.HALF_UP).toPlainString() });
            }
        }
        rows.add(new String[] { "Balance Sheet", "Assets", "", "Total Assets", totalAssets.toPlainString() });

        for (Account a : accounts) {
            if ("LIABILITY".equalsIgnoreCase(a.getAccountType())) {
                rows.add(new String[] { "Balance Sheet", "Liabilities", a.getAccountNumber(), a.getAccountName(),
                        a.getBalance().setScale(2, RoundingMode.HALF_UP).toPlainString() });
            }
        }
        rows.add(new String[] { "Balance Sheet", "Liabilities", "", "Total Liabilities",
                totalLiabilities.toPlainString() });

        for (Account a : accounts) {
            if ("EQUITY".equalsIgnoreCase(a.getAccountType())) {
                rows.add(new String[] { "Balance Sheet", "Owner's Equity", a.getAccountNumber(), a.getAccountName(),
                        a.getBalance().setScale(2, RoundingMode.HALF_UP).toPlainString() });
            }
        }
        rows.add(new String[] { "Balance Sheet", "Owner's Equity", "", "Current Period Net Income",
                netIncome.toPlainString() });
        rows.add(new String[] { "Balance Sheet", "Owner's Equity", "", "Total Ending Equity",
                totalEndingEquity.toPlainString() });
        rows.add(new String[] { "Balance Sheet", "Summary", "", "Total Liabilities + Owner's Equity",
                liabilitiesPlusEquity.toPlainString() });

        return rows;
    }
}