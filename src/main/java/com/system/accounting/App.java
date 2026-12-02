package com.system.accounting;

import com.system.accounting.db.DatabaseManager;
import com.system.accounting.model.Account;
import com.system.accounting.model.Transaction;
import com.system.accounting.model.TransactionLine;
import com.system.accounting.service.AccountingService;
import com.system.accounting.service.ReportService;
import com.system.accounting.service.TransactionValidator;
import com.system.accounting.util.ReportExporter;

import javafx.application.Application;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.util.StringConverter;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URL;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Consumer;

public class App extends Application {

    private final AccountingService accountingService = new AccountingService();
    private final ReportService reportService = new ReportService(accountingService);

    private StackPane mainContentArea;
    private Button[] mainNavButtons;

    @Override
    public void start(Stage primaryStage) {
        DatabaseManager.initializeDatabase();
        accountingService.reconcileAccountBalances();

        try {
            URL fxmlUrl = getClass().getResource("/com/system/accounting/login.fxml");
            if (fxmlUrl == null) {
                fxmlUrl = getClass().getResource("login.fxml");
            }
            if (fxmlUrl == null) {
                System.err.println("WARNING: login.fxml not found on classpath. Launching main dashboard directly.");
                showMainDashboard(primaryStage);
                return;
            }

            FXMLLoader fxmlLoader = new FXMLLoader(fxmlUrl);
            Scene scene = new Scene(fxmlLoader.load(), 380, 550);
            applyStylesheet(scene);

            primaryStage.setTitle("System Login - Accounting & Financial Management");
            primaryStage.setScene(scene);
            primaryStage.show();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void applyStylesheet(Scene scene) {
        URL cssUrl = getClass().getResource("/com/system/accounting/style.css");
        if (cssUrl == null) {
            cssUrl = getClass().getResource("style.css");
        }
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        } else {
            System.err.println("WARNING: style.css could not be found on the classpath!");
        }
    }

    public void showMainDashboard(Stage primaryStage) {
        DatabaseManager.initializeDatabase();
        accountingService.reconcileAccountBalances();
        primaryStage.setTitle("Professional Accounting & Financial Management System");

        BorderPane rootLayout = new BorderPane();

        VBox sidebar = new VBox(8);
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPrefWidth(244);

        Label brandLabel = new Label("Accounting Pro");
        brandLabel.getStyleClass().add("sidebar-header");

        Label brandSub = new Label("DOUBLE-ENTRY LEDGER");
        brandSub.getStyleClass().add("sidebar-badge");

        VBox brandBlock = new VBox(2, brandLabel, brandSub);
        brandBlock.setPadding(new Insets(0, 0, 14, 8));

        Button btnDashboard = new Button("Dashboard Overview");
        Button btnNewTx = new Button("+ New Transaction");
        Button btnHistory = new Button("Transaction History");
        Button btnAccounts = new Button("Chart of Accounts");
        Button btnJournal = new Button("General Journal");
        Button btnLedger = new Button("General Ledger");
        Button btnReports = new Button("Statements & Trial Bal.");

        mainNavButtons = new Button[] { btnDashboard, btnNewTx, btnHistory, btnAccounts, btnJournal, btnLedger,
                btnReports };
        for (Button btn : mainNavButtons) {
            btn.getStyleClass().add("sidebar-button");
        }
        btnDashboard.getStyleClass().add("sidebar-button-active");

        sidebar.getChildren().addAll(
                brandBlock, btnDashboard, btnNewTx, btnHistory, btnAccounts, btnJournal, btnLedger, btnReports);

        mainContentArea = new StackPane();
        mainContentArea.setPadding(new Insets(20));
        mainContentArea.getStyleClass().add("content-canvas");

        Runnable goToNewTx = () -> {
            setActiveNav(mainNavButtons, btnNewTx);
            mainContentArea.getChildren().setAll(createNewTransactionView());
        };
        Runnable goToJournal = () -> {
            setActiveNav(mainNavButtons, btnJournal);
            mainContentArea.getChildren().setAll(createGeneralJournalView());
        };
        Runnable goToReports = () -> {
            setActiveNav(mainNavButtons, btnReports);
            mainContentArea.getChildren().setAll(createBalanceSheetView());
        };

        mainContentArea.getChildren().setAll(createDashboardOverviewView(goToNewTx, goToJournal, goToReports));

        btnDashboard.setOnAction(e -> {
            setActiveNav(mainNavButtons, btnDashboard);
            mainContentArea.getChildren().setAll(createDashboardOverviewView(goToNewTx, goToJournal, goToReports));
        });
        btnNewTx.setOnAction(e -> goToNewTx.run());
        btnHistory.setOnAction(e -> {
            setActiveNav(mainNavButtons, btnHistory);
            mainContentArea.getChildren().setAll(createTransactionHistoryView());
        });
        btnAccounts.setOnAction(e -> {
            setActiveNav(mainNavButtons, btnAccounts);
            mainContentArea.getChildren()
                    .setAll(createAccountsView(acc -> navigateToLedgerWithAccount(btnLedger, acc)));
        });
        btnJournal.setOnAction(e -> goToJournal.run());
        btnLedger.setOnAction(e -> {
            setActiveNav(mainNavButtons, btnLedger);
            mainContentArea.getChildren().setAll(createGeneralLedgerView(null));
        });
        btnReports.setOnAction(e -> goToReports.run());

        rootLayout.setLeft(sidebar);
        rootLayout.setCenter(mainContentArea);

        Scene scene = new Scene(rootLayout, 1280, 800);
        applyStylesheet(scene);

        primaryStage.setScene(scene);
        primaryStage.show();
    }

    private void navigateToLedgerWithAccount(Button btnLedger, Account preselected) {
        if (mainNavButtons != null) {
            setActiveNav(mainNavButtons, btnLedger);
        }
        if (mainContentArea != null) {
            mainContentArea.getChildren().setAll(createGeneralLedgerView(preselected));
        }
    }

    private void setActiveNav(Button[] buttons, Button activeBtn) {
        for (Button b : buttons) {
            b.getStyleClass().removeAll("sidebar-button-active", "sidebar-button");
            b.getStyleClass().add("sidebar-button");
        }
        activeBtn.getStyleClass().remove("sidebar-button");
        activeBtn.getStyleClass().add("sidebar-button-active");
    }

    private ScrollPane createDashboardOverviewView(Runnable onQuickNewTx, Runnable onQuickJournal,
            Runnable onQuickReports) {
        VBox root = new VBox(18);
        root.setPadding(new Insets(10));
        root.getStyleClass().add("content-canvas");

        HBox headerRow = new HBox(12);
        headerRow.setAlignment(Pos.CENTER_LEFT);

        VBox titleBox = new VBox(4);
        Label title = new Label("Financial Dashboard Overview");
        title.getStyleClass().add("page-title");
        Label subtitle = new Label("Real-time double-entry account totals, equation health, and recent activity");
        subtitle.getStyleClass().add("page-subtitle");
        titleBox.getChildren().addAll(title, subtitle);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button quickPostBtn = new Button("+ Post Entry");
        quickPostBtn.getStyleClass().add("action-button");
        quickPostBtn.setOnAction(e -> onQuickNewTx.run());

        Button reconcileBtn = new Button("Reconcile Balances");
        reconcileBtn.getStyleClass().add("secondary-button");

        Button resetDemoBtn = new Button("Reset & Seed Sample Data");
        resetDemoBtn.getStyleClass().add("secondary-button");

        headerRow.getChildren().addAll(titleBox, spacer, quickPostBtn, reconcileBtn, resetDemoBtn);

        HBox metricsRow = new HBox(15);

        VBox healthCard = new VBox(14);
        healthCard.getStyleClass().add("dashboard-card");

        HBox healthHeader = new HBox(10);
        healthHeader.setAlignment(Pos.CENTER_LEFT);
        Label healthTitle = new Label("Accounting Equation & System Integrity");
        healthTitle.getStyleClass().add("section-label");

        Region healthSpacer = new Region();
        HBox.setHgrow(healthSpacer, Priority.ALWAYS);

        Label equationBadge = new Label("EQUATION VERIFIED");
        equationBadge.getStyleClass().add("badge-success");
        healthHeader.getChildren().addAll(healthTitle, healthSpacer, equationBadge);

        HBox formulaStrip = new HBox(10);
        formulaStrip.setAlignment(Pos.CENTER_LEFT);
        formulaStrip.getStyleClass().add("equation-strip");

        Label assetsFormulaLbl = new Label("Assets: $14,000.00");
        assetsFormulaLbl.getStyleClass().add("equation-chip-primary");

        Label eqSignLbl = new Label("=");
        eqSignLbl.getStyleClass().add("equation-operator");

        Label liabEquityFormulaLbl = new Label(
                "Liabilities ($0.00) + Equity ($10,000.00) + Net Income ($4,000.00) = $14,000.00");
        liabEquityFormulaLbl.getStyleClass().add("equation-chip-neutral");

        formulaStrip.getChildren().addAll(assetsFormulaLbl, eqSignLbl, liabEquityFormulaLbl);

        HBox metaPills = new HBox(10);
        metaPills.setAlignment(Pos.CENTER_LEFT);

        Label dbPill = new Label("SQLite: accounting.db");
        dbPill.getStyleClass().add("info-pill");
        Label fkPill = new Label("Foreign Keys: ENFORCED");
        fkPill.getStyleClass().add("info-pill");
        Label acctCountPill = new Label("Accounts: 0");
        acctCountPill.getStyleClass().add("info-pill");
        Label txCountPill = new Label("Entries: 0");
        txCountPill.getStyleClass().add("info-pill");

        metaPills.getChildren().addAll(dbPill, fkPill, acctCountPill, txCountPill);
        healthCard.getChildren().addAll(healthHeader, formulaStrip, metaPills);

        HBox lowerSplit = new HBox(16);

        VBox recentCard = new VBox(10);
        recentCard.getStyleClass().add("dashboard-card");
        HBox.setHgrow(recentCard, Priority.ALWAYS);

        HBox recentHeader = new HBox(10);
        recentHeader.setAlignment(Pos.CENTER_LEFT);
        Label recentTitle = new Label("Recent Journal Entries");
        recentTitle.getStyleClass().add("section-label");
        HBox.setHgrow(recentTitle, Priority.ALWAYS);

        Button viewJournalLink = new Button("Open General Journal");
        viewJournalLink.getStyleClass().add("secondary-button");
        viewJournalLink.setOnAction(e -> onQuickJournal.run());
        recentHeader.getChildren().addAll(recentTitle, viewJournalLink);

        VBox recentListBox = new VBox(8);
        recentCard.getChildren().addAll(recentHeader, recentListBox);

        VBox snapshotCard = new VBox(12);
        snapshotCard.getStyleClass().add("dashboard-card");
        snapshotCard.setPrefWidth(360);

        Label snapTitle = new Label("Period Performance Snapshot");
        snapTitle.getStyleClass().add("section-label");

        Label netIncomeRowLbl = new Label("Net Income (Rev - Exp):");
        netIncomeRowLbl.getStyleClass().add("helper-text");
        Label netIncomeValLbl = new Label("$0.00");
        netIncomeValLbl.getStyleClass().add("kpi-value");

        Label equityTotalRowLbl = new Label("Total Ending Equity (Contributed + Net Income):");
        equityTotalRowLbl.getStyleClass().add("helper-text");
        Label equityTotalValLbl = new Label("$0.00");
        equityTotalValLbl.getStyleClass().add("section-label");

        Button openStatementsBtn = new Button("Open Statements & Trial Balance");
        openStatementsBtn.getStyleClass().add("action-button");
        openStatementsBtn.setMaxWidth(Double.MAX_VALUE);
        openStatementsBtn.setOnAction(e -> onQuickReports.run());

        snapshotCard.getChildren().addAll(
                snapTitle,
                new Separator(),
                netIncomeRowLbl,
                netIncomeValLbl,
                new Separator(),
                equityTotalRowLbl,
                equityTotalValLbl,
                openStatementsBtn);

        lowerSplit.getChildren().addAll(recentCard, snapshotCard);

        Label statusBanner = new Label();
        statusBanner.setWrapText(true);

        Runnable refreshDashboard = () -> {
            List<Account> allAccounts = accountingService.getAllAccounts();
            List<Transaction> allTx = accountingService.getAllTransactions();

            BigDecimal assets = reportService.sumByAccountType(allAccounts, "ASSET");
            BigDecimal liabilities = reportService.sumByAccountType(allAccounts, "LIABILITY");
            BigDecimal equity = reportService.sumByAccountType(allAccounts, "EQUITY");
            BigDecimal revenue = reportService.sumByAccountType(allAccounts, "REVENUE");
            BigDecimal expenses = reportService.sumByAccountType(allAccounts, "EXPENSE");

            BigDecimal netIncome = revenue.subtract(expenses).setScale(2, RoundingMode.HALF_UP);
            BigDecimal endingEquity = equity.add(netIncome).setScale(2, RoundingMode.HALF_UP);
            BigDecimal rightSide = liabilities.add(endingEquity).setScale(2, RoundingMode.HALF_UP);
            boolean balanced = assets.compareTo(rightSide) == 0;

            metricsRow.getChildren().setAll(
                    createMetricCard("Total Assets", assets, "#16A34A", "DEBIT NORMAL"),
                    createMetricCard("Total Liabilities", liabilities, "#DC2626", "CREDIT NORMAL"),
                    createMetricCard("Total Revenue", revenue, "#2563EB", "INCOME"),
                    createMetricCard("Total Expenses", expenses, "#D97706", "OPERATING"));

            equationBadge.setText(balanced ? "EQUATION BALANCED" : "OUT OF BALANCE");
            equationBadge.getStyleClass().removeAll("badge-success", "badge-error");
            equationBadge.getStyleClass().add(balanced ? "badge-success" : "badge-error");

            assetsFormulaLbl.setText("Assets: " + AccountingService.formatCurrency(assets));
            liabEquityFormulaLbl.setText(String.format(
                    "Liabilities (%s) + Equity (%s) + Net Income (%s) = %s",
                    AccountingService.formatCurrency(liabilities),
                    AccountingService.formatCurrency(equity),
                    AccountingService.formatCurrency(netIncome),
                    AccountingService.formatCurrency(rightSide)));

            acctCountPill.setText("Accounts: " + allAccounts.size());
            txCountPill.setText("Entries: " + allTx.size());

            netIncomeValLbl.setText(AccountingService.formatCurrency(netIncome));
            equityTotalValLbl.setText(AccountingService.formatCurrency(endingEquity));

            recentListBox.getChildren().clear();
            int limit = Math.min(4, allTx.size());
            if (limit == 0) {
                Label emptyLbl = new Label("No transactions posted yet.");
                emptyLbl.getStyleClass().add("helper-text");
                recentListBox.getChildren().add(emptyLbl);
            } else {
                for (int i = 0; i < limit; i++) {
                    Transaction tx = allTx.get(i);
                    BigDecimal txAmt = tx.getLines().stream()
                            .filter(l -> "DEBIT".equalsIgnoreCase(l.getType()))
                            .map(TransactionLine::getAmount)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);

                    HBox row = new HBox(10);
                    row.setAlignment(Pos.CENTER_LEFT);
                    row.getStyleClass().add("activity-row");

                    Label idBadge = new Label("#" + tx.getId());
                    idBadge.getStyleClass().add("tx-id-badge");

                    VBox descCol = new VBox(2);
                    Label descLbl = new Label(tx.getDescription());
                    descLbl.getStyleClass().add("section-label");
                    Label dateLbl = new Label(tx.getDate().toString());
                    dateLbl.getStyleClass().add("helper-text");
                    descCol.getChildren().addAll(descLbl, dateLbl);
                    HBox.setHgrow(descCol, Priority.ALWAYS);

                    Label amtLbl = new Label(AccountingService.formatCurrency(txAmt));
                    amtLbl.getStyleClass().add("activity-amount");

                    row.getChildren().addAll(idBadge, descCol, amtLbl);
                    recentListBox.getChildren().add(row);
                }
            }
        };

        refreshDashboard.run();
        String nowStamp = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        setStatus(statusBanner, "Dashboard synced and balances verified at " + nowStamp + ".", false);

        reconcileBtn.setOnAction(e -> {
            boolean ok = accountingService.reconcileAccountBalances();
            refreshDashboard.run();
            String ts = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
            setStatus(statusBanner,
                    ok ? "All account balances reconciled against transaction lines (" + ts + ")."
                            : "Failed to reconcile account balances.",
                    !ok);
        });

        resetDemoBtn.setOnAction(e -> {
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
            confirm.setTitle("Reset & Seed Sample Data");
            confirm.setHeaderText("Reset existing transactions and load clean sample data?");
            confirm.setContentText(
                    "This will clear current transaction entries, reset balances to $0.00, and insert 5 balanced double-entry sample transactions.");
            Optional<ButtonType> choice = confirm.showAndWait();
            if (choice.isPresent() && choice.get() == ButtonType.OK) {
                if (DatabaseManager.resetAndSeedSampleData()) {
                    accountingService.reconcileAccountBalances();
                    refreshDashboard.run();
                    String ts = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
                    setStatus(statusBanner,
                            "Database reset and seeded with 5 balanced sample transactions (" + ts + ").",
                            false);
                } else {
                    setStatus(statusBanner, "Failed to reset sample data.", true);
                }
            }
        });

        root.getChildren().addAll(headerRow, metricsRow, healthCard, lowerSplit, statusBanner);

        ScrollPane scrollPane = new ScrollPane(root);
        scrollPane.setFitToWidth(true);
        scrollPane.getStyleClass().add("clean-scroll");
        return scrollPane;
    }

    private VBox createMetricCard(String title, BigDecimal amount, String accentColor, String tagText) {
        VBox card = new VBox(8);
        card.getStyleClass().add("kpi-card");
        card.setPrefWidth(220);
        HBox.setHgrow(card, Priority.ALWAYS);
        card.setStyle("-fx-border-color: #E2E8F0 #E2E8F0 #E2E8F0 " + accentColor + "; -fx-border-width: 1 1 1 4;");

        HBox topRow = new HBox(6);
        topRow.setAlignment(Pos.CENTER_LEFT);
        Label lblTitle = new Label(title);
        lblTitle.getStyleClass().add("kpi-title");
        HBox.setHgrow(lblTitle, Priority.ALWAYS);

        Label tagLbl = new Label(tagText);
        tagLbl.getStyleClass().add("kpi-tag");
        topRow.getChildren().addAll(lblTitle, tagLbl);

        Label lblAmount = new Label(AccountingService.formatCurrency(amount));
        lblAmount.getStyleClass().add("kpi-value");

        card.getChildren().addAll(topRow, lblAmount);
        return card;
    }

    private static class CompoundLineDraft {
        final ComboBox<Account> accountCombo;
        final ComboBox<String> typeCombo;
        final TextField amountField;

        CompoundLineDraft(ComboBox<Account> accountCombo, ComboBox<String> typeCombo, TextField amountField) {
            this.accountCombo = accountCombo;
            this.typeCombo = typeCombo;
            this.amountField = amountField;
        }
    }

    private ScrollPane createNewTransactionView() {
        VBox wrapper = new VBox(16);
        wrapper.setPadding(new Insets(10));
        wrapper.getStyleClass().add("content-canvas");

        VBox card = new VBox(18);
        card.getStyleClass().add("dashboard-card");

        HBox titleRow = new HBox(12);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        VBox titleBox = new VBox(4);
        Label title = new Label("Record New Double-Entry Transaction");
        title.getStyleClass().add("page-title");
        Label subtitle = new Label(
                "Post a quick simple entry (1 Debit / 1 Credit) or switch to Compound Mode for multiple lines.");
        subtitle.getStyleClass().add("page-subtitle");
        titleBox.getChildren().addAll(title, subtitle);
        HBox.setHgrow(titleBox, Priority.ALWAYS);

        ToggleGroup modeGroup = new ToggleGroup();
        ToggleButton simpleModeBtn = new ToggleButton("Simple Entry (1 Dr / 1 Cr)");
        ToggleButton compoundModeBtn = new ToggleButton("Compound Entry (Multi-Line)");
        simpleModeBtn.setToggleGroup(modeGroup);
        compoundModeBtn.setToggleGroup(modeGroup);
        simpleModeBtn.setSelected(true);
        simpleModeBtn.getStyleClass().add("secondary-button");
        compoundModeBtn.getStyleClass().add("secondary-button");

        HBox modeBar = new HBox(8, simpleModeBtn, compoundModeBtn);
        modeBar.setAlignment(Pos.CENTER_RIGHT);
        titleRow.getChildren().addAll(titleBox, modeBar);

        VBox guideBox = new VBox(6);
        guideBox.getStyleClass().add("guide-card");
        Label guideTitle = new Label("Quick Double-Entry Cheat Sheet (Common Examples)");
        guideTitle.getStyleClass().add("section-label");
        Label guideBody = new Label(
                "• Cash Sale / Service Paid Now      ->  Debit: Cash                 |  Credit: Sales Revenue\n"
                        + "• Sale Billed on Credit (Invoice)   ->  Debit: Accounts Receivable  |  Credit: Sales Revenue\n"
                        + "• Collect Customer Invoice          ->  Debit: Cash                 |  Credit: Accounts Receivable\n"
                        + "• Pay Rent or Utility Bill          ->  Debit: Rent / Utilities Exp.|  Credit: Cash\n"
                        + "• Owner Capital Investment          ->  Debit: Cash                 |  Credit: Owner Equity");
        guideBody.getStyleClass().add("helper-text");
        guideBox.getChildren().addAll(guideTitle, guideBody);

        DatePicker datePicker = new DatePicker(LocalDate.now());
        datePicker.setPrefWidth(260);

        TextField descField = new TextField();
        descField.setPromptText("e.g., Web design service paid in cash");
        descField.setPrefWidth(460);

        GridPane sharedHeaderGrid = new GridPane();
        sharedHeaderGrid.setHgap(18);
        sharedHeaderGrid.setVgap(14);
        Label lblDate = new Label("Transaction Date:");
        lblDate.getStyleClass().add("section-label");
        Label lblDesc = new Label("Description / Memo:");
        lblDesc.getStyleClass().add("section-label");
        sharedHeaderGrid.addRow(0, lblDate, datePicker);
        sharedHeaderGrid.addRow(1, lblDesc, descField);

        // Simple Entry Pane
        GridPane simpleGrid = new GridPane();
        simpleGrid.setHgap(18);
        simpleGrid.setVgap(16);

        ComboBox<Account> debitAccountCombo = createAccountComboBox();
        debitAccountCombo.setPromptText("Select account to DEBIT...");
        debitAccountCombo.setPrefWidth(460);

        Label debitImpactLbl = new Label("Select a Debit account to preview its balance impact.");
        debitImpactLbl.getStyleClass().add("helper-text");

        ComboBox<Account> creditAccountCombo = createAccountComboBox();
        creditAccountCombo.setPromptText("Select account to CREDIT...");
        creditAccountCombo.setPrefWidth(460);

        Label creditImpactLbl = new Label("Select a Credit account to preview its balance impact.");
        creditImpactLbl.getStyleClass().add("helper-text");

        debitAccountCombo.valueProperty().addListener((obs, oldVal, newVal) -> debitImpactLbl.setText(newVal == null
                ? "Select a Debit account to preview its balance impact."
                : TransactionValidator.describeEntryEffect(newVal, "DEBIT")));

        creditAccountCombo.valueProperty().addListener((obs, oldVal, newVal) -> creditImpactLbl.setText(newVal == null
                ? "Select a Credit account to preview its balance impact."
                : TransactionValidator.describeEntryEffect(newVal, "CREDIT")));

        TextField simpleAmountField = new TextField();
        simpleAmountField.setPromptText("e.g., 1500.00");
        simpleAmountField.setPrefWidth(260);

        Label lblDebit = new Label("Debit Account (Where value goes / Expense):");
        lblDebit.getStyleClass().add("section-label");
        Label lblCredit = new Label("Credit Account (Source of value / Revenue):");
        lblCredit.getStyleClass().add("section-label");
        Label lblAmount = new Label("Amount ($):");
        lblAmount.getStyleClass().add("section-label");

        simpleGrid.addRow(0, lblDebit, new VBox(4, debitAccountCombo, debitImpactLbl));
        simpleGrid.addRow(1, lblCredit, new VBox(4, creditAccountCombo, creditImpactLbl));
        simpleGrid.addRow(2, lblAmount, simpleAmountField);

        // Compound Entry Pane
        VBox compoundBox = new VBox(12);
        compoundBox.setVisible(false);
        compoundBox.setManaged(false);

        VBox compoundLinesContainer = new VBox(8);
        List<CompoundLineDraft> lineDrafts = new ArrayList<>();

        HBox balanceSummaryBar = new HBox(14);
        balanceSummaryBar.setAlignment(Pos.CENTER_LEFT);
        balanceSummaryBar.getStyleClass().add("equation-strip");

        Label sumDebitsLbl = new Label("Total Debits: $0.00");
        sumDebitsLbl.getStyleClass().add("equation-chip-primary");
        Label sumCreditsLbl = new Label("Total Credits: $0.00");
        sumCreditsLbl.getStyleClass().add("info-pill");
        Label diffLbl = new Label("Difference: $0.00");
        diffLbl.getStyleClass().add("helper-text");
        Region balSpacer = new Region();
        HBox.setHgrow(balSpacer, Priority.ALWAYS);
        Label balBadge = new Label("UNBALANCED");
        balBadge.getStyleClass().add("badge-error");

        balanceSummaryBar.getChildren().addAll(sumDebitsLbl, sumCreditsLbl, diffLbl, balSpacer, balBadge);

        Runnable recomputeCompoundTotals = () -> {
            BigDecimal drSum = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            BigDecimal crSum = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

            for (CompoundLineDraft draft : lineDrafts) {
                TransactionValidator.ValidationResult amtRes = TransactionValidator
                        .parsePositiveAmount(draft.amountField.getText());
                if (amtRes.isValid()) {
                    String side = draft.typeCombo.getValue();
                    if ("DEBIT".equalsIgnoreCase(side)) {
                        drSum = drSum.add(amtRes.getParsedAmount());
                    } else if ("CREDIT".equalsIgnoreCase(side)) {
                        crSum = crSum.add(amtRes.getParsedAmount());
                    }
                }
            }

            BigDecimal diff = drSum.subtract(crSum).abs().setScale(2, RoundingMode.HALF_UP);
            boolean balanced = drSum.compareTo(BigDecimal.ZERO) > 0 && drSum.compareTo(crSum) == 0;

            sumDebitsLbl.setText("Total Debits: " + AccountingService.formatCurrency(drSum));
            sumCreditsLbl.setText("Total Credits: " + AccountingService.formatCurrency(crSum));
            diffLbl.setText("Difference: " + AccountingService.formatCurrency(diff));

            balBadge.setText(balanced ? "BALANCED" : "UNBALANCED");
            balBadge.getStyleClass().removeAll("badge-success", "badge-error");
            balBadge.getStyleClass().add(balanced ? "badge-success" : "badge-error");
        };

        Runnable addCompoundRow = () -> {
            ComboBox<String> sideCombo = new ComboBox<>(FXCollections.observableArrayList("DEBIT", "CREDIT"));
            sideCombo.setValue(lineDrafts.size() % 2 == 0 ? "DEBIT" : "CREDIT");
            sideCombo.setPrefWidth(120);

            ComboBox<Account> acctCombo = createAccountComboBox();
            acctCombo.setPromptText("Select account...");
            acctCombo.setPrefWidth(360);
            HBox.setHgrow(acctCombo, Priority.ALWAYS);

            TextField amtField = new TextField();
            amtField.setPromptText("0.00");
            amtField.setPrefWidth(140);

            Button removeBtn = new Button("Remove");
            removeBtn.getStyleClass().add("danger-button");

            CompoundLineDraft draft = new CompoundLineDraft(acctCombo, sideCombo, amtField);
            sideCombo.valueProperty().addListener((obs, o, n) -> recomputeCompoundTotals.run());
            amtField.textProperty().addListener((obs, o, n) -> recomputeCompoundTotals.run());
            removeBtn.setOnAction(ev -> {
                if (lineDrafts.size() <= 2) {
                    return;
                }
                lineDrafts.remove(draft);
                compoundLinesContainer.getChildren().removeIf(node -> node.getUserData() == draft);
                recomputeCompoundTotals.run();
            });

            HBox row = new HBox(10, sideCombo, acctCombo, amtField, removeBtn);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setUserData(draft);

            lineDrafts.add(draft);
            compoundLinesContainer.getChildren().add(row);
            recomputeCompoundTotals.run();
        };

        addCompoundRow.run();
        addCompoundRow.run();

        Button addLineBtn = new Button("+ Add Journal Line");
        addLineBtn.getStyleClass().add("secondary-button");
        addLineBtn.setOnAction(e -> addCompoundRow.run());

        compoundBox.getChildren().addAll(compoundLinesContainer, addLineBtn, balanceSummaryBar);

        Label statusLabel = new Label();
        statusLabel.setWrapText(true);

        modeGroup.selectedToggleProperty().addListener((obs, oldToggle, newToggle) -> {
            boolean isCompound = newToggle == compoundModeBtn;
            simpleGrid.setVisible(!isCompound);
            simpleGrid.setManaged(!isCompound);
            compoundBox.setVisible(isCompound);
            compoundBox.setManaged(isCompound);
            if (isCompound) {
                recomputeCompoundTotals.run();
            }
            statusLabel.setText("");
        });

        Button submitBtn = new Button("Post Balanced Transaction");
        submitBtn.getStyleClass().add("action-button");

        Runnable postAction = () -> {
            if (compoundModeBtn.isSelected()) {
                if (datePicker.getValue() == null) {
                    setStatus(statusLabel, "Error: Please select a valid transaction date.", true);
                    return;
                }
                String desc = descField.getText() != null ? descField.getText().trim() : "";
                if (desc.isEmpty()) {
                    setStatus(statusLabel, "Error: Please enter a transaction description or memo.", true);
                    return;
                }

                Transaction tx = new Transaction(datePicker.getValue(), desc);
                for (int i = 0; i < lineDrafts.size(); i++) {
                    CompoundLineDraft draft = lineDrafts.get(i);
                    Account acct = draft.accountCombo.getValue();
                    String side = draft.typeCombo.getValue();
                    if (acct == null) {
                        setStatus(statusLabel, "Error: Please select an account on line #" + (i + 1) + ".", true);
                        return;
                    }
                    TransactionValidator.ValidationResult amtRes = TransactionValidator
                            .parsePositiveAmount(draft.amountField.getText());
                    if (!amtRes.isValid()) {
                        setStatus(statusLabel, "Line #" + (i + 1) + " — " + amtRes.getMessage(), true);
                        return;
                    }
                    tx.addLine(new TransactionLine(acct.getId(), side, amtRes.getParsedAmount()));
                }

                TransactionValidator.ValidationResult txCheck = TransactionValidator.validateTransaction(tx);
                if (!txCheck.isValid()) {
                    setStatus(statusLabel, txCheck.getMessage(), true);
                    return;
                }

                if (accountingService.saveTransaction(tx)) {
                    setStatus(statusLabel,
                            "Success! Posted compound entry ("
                                    + AccountingService.formatCurrency(txCheck.getParsedAmount())
                                    + " balanced across " + tx.getLines().size() + " lines).",
                            false);
                    descField.clear();
                    for (CompoundLineDraft draft : lineDrafts) {
                        draft.accountCombo
                                .setItems(FXCollections.observableArrayList(accountingService.getAllAccounts()));
                        draft.accountCombo.getSelectionModel().clearSelection();
                        draft.accountCombo.setValue(null);
                        draft.amountField.clear();
                    }
                    recomputeCompoundTotals.run();
                } else {
                    setStatus(statusLabel, "Error: Failed to save compound transaction to database.", true);
                }
                return;
            }

            TransactionValidator.ValidationResult result = TransactionValidator.validateNewSimpleEntry(
                    datePicker.getValue(),
                    descField.getText(),
                    debitAccountCombo.getValue(),
                    creditAccountCombo.getValue(),
                    simpleAmountField.getText());

            if (!result.isValid()) {
                setStatus(statusLabel, result.getMessage(), true);
                return;
            }

            BigDecimal amount = result.getParsedAmount();
            Account debitAcc = debitAccountCombo.getValue();
            Account creditAcc = creditAccountCombo.getValue();

            Transaction tx = new Transaction(datePicker.getValue(), descField.getText().trim());
            tx.addLine(new TransactionLine(debitAcc.getId(), "DEBIT", amount));
            tx.addLine(new TransactionLine(creditAcc.getId(), "CREDIT", amount));

            if (accountingService.saveTransaction(tx)) {
                setStatus(statusLabel,
                        "Success! Posted " + AccountingService.formatCurrency(amount)
                                + " (Debit: " + debitAcc.getAccountName()
                                + " | Credit: " + creditAcc.getAccountName() + ").",
                        false);
                descField.clear();
                simpleAmountField.clear();
                debitAccountCombo.setItems(FXCollections.observableArrayList(accountingService.getAllAccounts()));
                creditAccountCombo.setItems(FXCollections.observableArrayList(accountingService.getAllAccounts()));
                debitAccountCombo.getSelectionModel().clearSelection();
                debitAccountCombo.setValue(null);
                creditAccountCombo.getSelectionModel().clearSelection();
                creditAccountCombo.setValue(null);
            } else {
                setStatus(statusLabel, "Error: Failed to save balanced transaction to database.", true);
            }
        };

        submitBtn.setOnAction(e -> postAction.run());
        simpleAmountField.setOnAction(e -> postAction.run());

        card.getChildren().addAll(titleRow, guideBox, sharedHeaderGrid, simpleGrid, compoundBox, submitBtn,
                statusLabel);
        wrapper.getChildren().add(card);

        ScrollPane scroll = new ScrollPane(wrapper);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("clean-scroll");
        return scroll;
    }

    private VBox createTransactionHistoryView() {
        VBox wrapper = new VBox(16);
        wrapper.setPadding(new Insets(10));
        wrapper.getStyleClass().add("content-canvas");

        VBox card = new VBox(14);
        card.getStyleClass().add("dashboard-card");
        VBox.setVgrow(card, Priority.ALWAYS);

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("Transaction History Log");
        title.getStyleClass().add("page-title");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button reverseBtn = new Button("Reverse Selected Entry");
        reverseBtn.getStyleClass().add("secondary-button");

        Button refreshBtn = new Button("Refresh History");
        refreshBtn.getStyleClass().add("action-button");

        header.getChildren().addAll(title, spacer, reverseBtn, refreshBtn);

        HBox filterBar = new HBox(10);
        filterBar.setAlignment(Pos.CENTER_LEFT);

        TextField searchField = new TextField();
        searchField.setPromptText("Search Tx #, description...");
        searchField.setPrefWidth(220);

        Label fromLbl = new Label("From:");
        fromLbl.getStyleClass().add("section-label");
        DatePicker fromDatePicker = new DatePicker();
        fromDatePicker.setPrefWidth(140);

        Label toLbl = new Label("To:");
        toLbl.getStyleClass().add("section-label");
        DatePicker toDatePicker = new DatePicker();
        toDatePicker.setPrefWidth(140);

        Button clearFilterBtn = new Button("Clear Filters");
        clearFilterBtn.getStyleClass().add("secondary-button");

        filterBar.getChildren().addAll(searchField, fromLbl, fromDatePicker, toLbl, toDatePicker, clearFilterBtn);

        ObservableList<Transaction> masterList = FXCollections
                .observableArrayList(accountingService.getAllTransactions());
        Set<Integer> reversedTxIds = new HashSet<>(AccountingService.findReversedTransactionIds(masterList));

        FilteredList<Transaction> filteredList = new FilteredList<>(masterList, tx -> true);

        Runnable applyFilters = () -> {
            String query = searchField.getText() != null ? searchField.getText().trim().toLowerCase() : "";
            LocalDate fromDate = fromDatePicker.getValue();
            LocalDate toDate = toDatePicker.getValue();

            filteredList.setPredicate(tx -> {
                if (tx == null) {
                    return false;
                }
                if (!query.isEmpty()) {
                    String idMatch = String.valueOf(tx.getId());
                    String descMatch = tx.getDescription() != null ? tx.getDescription().toLowerCase() : "";
                    if (!idMatch.contains(query) && !descMatch.contains(query)) {
                        return false;
                    }
                }
                if (fromDate != null && (tx.getDate() == null || tx.getDate().isBefore(fromDate))) {
                    return false;
                }
                if (toDate != null && (tx.getDate() == null || tx.getDate().isAfter(toDate))) {
                    return false;
                }
                return true;
            });
        };

        searchField.textProperty().addListener((obs, o, n) -> applyFilters.run());
        fromDatePicker.valueProperty().addListener((obs, o, n) -> applyFilters.run());
        toDatePicker.valueProperty().addListener((obs, o, n) -> applyFilters.run());
        searchField.setOnAction(e -> applyFilters.run());

        clearFilterBtn.setOnAction(e -> {
            searchField.clear();
            fromDatePicker.setValue(null);
            toDatePicker.setValue(null);
            applyFilters.run();
        });

        TableView<Transaction> table = new TableView<>(filteredList);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPlaceholder(
                new Label("No matching transactions found. Go to 'New Transaction' to post an entry."));
        VBox.setVgrow(table, Priority.ALWAYS);

        TableColumn<Transaction, String> colId = new TableColumn<>("Tx #");
        colId.setCellValueFactory(cell -> new SimpleStringProperty("#" + cell.getValue().getId()));
        colId.setMinWidth(60);
        colId.setPrefWidth(68);
        colId.setMaxWidth(80);

        TableColumn<Transaction, String> colDate = new TableColumn<>("Date");
        colDate.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getDate() != null ? cell.getValue().getDate().toString() : ""));
        colDate.setMinWidth(95);
        colDate.setPrefWidth(105);
        colDate.setMaxWidth(120);

        TableColumn<Transaction, String> colStatus = new TableColumn<>("Audit Status");
        colStatus.setMinWidth(115);
        colStatus.setPrefWidth(135);
        colStatus.setMaxWidth(155);
        colStatus.setCellValueFactory(cell -> {
            Transaction tx = cell.getValue();
            if (AccountingService.extractReversedTransactionId(tx) != null) {
                return new SimpleStringProperty("REVERSAL ENTRY");
            }
            if (reversedTxIds.contains(tx.getId())) {
                return new SimpleStringProperty("REVERSED");
            }
            return new SimpleStringProperty("POSTED");
        });

        TableColumn<Transaction, String> colAmount = new TableColumn<>("Amount");
        colAmount.setMinWidth(105);
        colAmount.setPrefWidth(120);
        colAmount.setMaxWidth(145);
        colAmount.setCellValueFactory(cell -> {
            BigDecimal total = cell.getValue().getLines().stream()
                    .filter(l -> "DEBIT".equalsIgnoreCase(l.getType()))
                    .map(TransactionLine::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            return new SimpleStringProperty(AccountingService.formatCurrency(total));
        });
        colAmount.setCellFactory(col -> createRightAlignedCell());

        TableColumn<Transaction, String> colDesc = new TableColumn<>("Description");
        colDesc.setCellValueFactory(new PropertyValueFactory<>("description"));
        colDesc.setMinWidth(200);
        colDesc.setMaxWidth(Double.MAX_VALUE);

        addColumns(table, colId, colDate, colDesc, colStatus, colAmount);

        VBox detailBox = new VBox(8);
        detailBox.getStyleClass().add("guide-card");

        Label detailTitle = new Label("Selected Transaction Journal Lines");
        detailTitle.getStyleClass().add("section-label");

        Label detailMeta = new Label("Click a transaction row above to inspect its paired Debit and Credit lines.");
        detailMeta.getStyleClass().add("helper-text");

        VBox detailLinesBox = new VBox(5);
        detailBox.getChildren().addAll(detailTitle, detailMeta, detailLinesBox);

        Label statusLabel = new Label();
        statusLabel.setWrapText(true);

        table.getSelectionModel().selectedItemProperty().addListener((obs, oldTx, selectedTx) -> {
            detailLinesBox.getChildren().clear();
            if (selectedTx == null) {
                detailMeta.setText("Click a transaction row above to inspect its paired Debit and Credit lines.");
                return;
            }
            Integer reversedOf = AccountingService.extractReversedTransactionId(selectedTx);
            String auditNote = reversedOf != null
                    ? "  •  [Reversal of Tx #" + reversedOf + "]"
                    : (reversedTxIds.contains(selectedTx.getId()) ? "  •  [Has Offsetting Reversal]" : "");

            detailMeta.setText(String.format("Entry #%d  •  Date: %s  •  %s%s",
                    selectedTx.getId(), selectedTx.getDate(), selectedTx.getDescription(), auditNote));

            for (TransactionLine line : selectedTx.getLines()) {
                boolean isDebit = "DEBIT".equalsIgnoreCase(line.getType());
                HBox lineRow = new HBox(10);
                lineRow.setAlignment(Pos.CENTER_LEFT);
                if (!isDebit) {
                    lineRow.setPadding(new Insets(0, 0, 0, 18));
                }

                Label typeBadge = new Label(line.getType().toUpperCase());
                typeBadge.setMinWidth(64);
                typeBadge.setAlignment(Pos.CENTER);
                typeBadge.setStyle(isDebit
                        ? "-fx-background-color: #DBEAFE; -fx-text-fill: #1D4ED8; -fx-font-weight: bold; -fx-font-size: 10.5px; -fx-padding: 2 6; -fx-background-radius: 5;"
                        : "-fx-background-color: #DCFCE7; -fx-text-fill: #15803D; -fx-font-weight: bold; -fx-font-size: 10.5px; -fx-padding: 2 6; -fx-background-radius: 5;");

                Label acctLbl = new Label(line.getAccountName());
                acctLbl.getStyleClass().add("section-label");
                HBox.setHgrow(acctLbl, Priority.ALWAYS);

                Label amtLbl = new Label(AccountingService.formatCurrency(line.getAmount()));
                amtLbl.getStyleClass().add("activity-amount");

                lineRow.getChildren().addAll(typeBadge, acctLbl, amtLbl);
                detailLinesBox.getChildren().add(lineRow);
            }
        });

        Runnable reloadHistory = () -> {
            List<Transaction> fresh = accountingService.getAllTransactions();
            reversedTxIds.clear();
            reversedTxIds.addAll(AccountingService.findReversedTransactionIds(fresh));
            masterList.setAll(fresh);
            table.getSelectionModel().clearSelection();
            applyFilters.run();
        };

        refreshBtn.setOnAction(e -> {
            reloadHistory.run();
            setStatus(statusLabel, "Transaction history refreshed.", false);
        });

        reverseBtn.setOnAction(e -> {
            Transaction selected = table.getSelectionModel().getSelectedItem();
            if (selected == null) {
                setStatus(statusLabel, "Select a transaction row first before reversing.", true);
                return;
            }

            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
            confirm.setTitle("Reverse Transaction");
            confirm.setHeaderText("Post an offsetting reversal entry for Tx #" + selected.getId() + "?");
            confirm.setContentText(
                    "This creates a new balanced entry with opposite Debit/Credit lines today while keeping audit history intact.");
            Optional<ButtonType> choice = confirm.showAndWait();
            if (choice.isPresent() && choice.get() == ButtonType.OK) {
                boolean reversed = accountingService.reverseTransaction(selected.getId());
                if (reversed) {
                    reloadHistory.run();
                    setStatus(statusLabel, "Posted offsetting reversal entry for Tx #" + selected.getId() + ".", false);
                } else {
                    setStatus(statusLabel, "Could not reverse Tx #" + selected.getId() + ".", true);
                }
            }
        });

        card.getChildren().addAll(header, filterBar, table, detailBox, statusLabel);
        wrapper.getChildren().add(card);
        return wrapper;
    }

    private VBox createAccountsView(Consumer<Account> onViewInLedger) {
        VBox wrapper = new VBox(16);
        wrapper.setPadding(new Insets(10));
        wrapper.getStyleClass().add("content-canvas");

        VBox card = new VBox(14);
        card.getStyleClass().add("dashboard-card");
        VBox.setVgrow(card, Priority.ALWAYS);

        HBox topHeader = new HBox(12);
        topHeader.setAlignment(Pos.CENTER_LEFT);

        VBox titleBox = new VBox(4);
        Label title = new Label("Chart of Accounts");
        title.getStyleClass().add("page-title");
        Label subtitle = new Label("Manage active asset, liability, equity, revenue, and expense accounts.");
        subtitle.getStyleClass().add("page-subtitle");
        titleBox.getChildren().addAll(title, subtitle);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button editAcctBtn = new Button("Edit Selected");
        editAcctBtn.getStyleClass().add("secondary-button");

        Button viewLedgerBtn = new Button("View in Ledger");
        viewLedgerBtn.getStyleClass().add("secondary-button");

        ComboBox<String> filterCombo = new ComboBox<>(
                FXCollections.observableArrayList("ALL", "ASSET", "LIABILITY", "EQUITY", "REVENUE", "EXPENSE"));
        filterCombo.getSelectionModel().selectFirst();
        filterCombo.setPrefWidth(135);

        Label filterLbl = new Label("Type:");
        filterLbl.getStyleClass().add("section-label");
        topHeader.getChildren().addAll(titleBox, spacer, editAcctBtn, viewLedgerBtn, filterLbl, filterCombo);

        HBox summaryStrip = new HBox(8);
        summaryStrip.setAlignment(Pos.CENTER_LEFT);
        summaryStrip.getStyleClass().add("equation-strip");
        Label sumAssetLbl = new Label("Assets: $0.00");
        sumAssetLbl.getStyleClass().add("info-pill");
        Label sumLiabLbl = new Label("Liabilities: $0.00");
        sumLiabLbl.getStyleClass().add("info-pill");
        Label sumEqLbl = new Label("Equity: $0.00");
        sumEqLbl.getStyleClass().add("info-pill");
        Label sumRevLbl = new Label("Revenue: $0.00");
        sumRevLbl.getStyleClass().add("info-pill");
        Label sumExpLbl = new Label("Expenses: $0.00");
        sumExpLbl.getStyleClass().add("info-pill");
        summaryStrip.getChildren().addAll(sumAssetLbl, sumLiabLbl, sumEqLbl, sumRevLbl, sumExpLbl);

        ObservableList<Account> accountsMaster = FXCollections.observableArrayList(accountingService.getAllAccounts());
        FilteredList<Account> filteredAccounts = new FilteredList<>(accountsMaster, acc -> true);

        Runnable refreshSummary = () -> {
            List<Account> current = new ArrayList<>(accountsMaster);
            sumAssetLbl.setText(
                    "Assets: " + AccountingService.formatCurrency(reportService.sumByAccountType(current, "ASSET")));
            sumLiabLbl.setText("Liabilities: "
                    + AccountingService.formatCurrency(reportService.sumByAccountType(current, "LIABILITY")));
            sumEqLbl.setText(
                    "Equity: " + AccountingService.formatCurrency(reportService.sumByAccountType(current, "EQUITY")));
            sumRevLbl.setText(
                    "Revenue: " + AccountingService.formatCurrency(reportService.sumByAccountType(current, "REVENUE")));
            sumExpLbl.setText("Expenses: "
                    + AccountingService.formatCurrency(reportService.sumByAccountType(current, "EXPENSE")));
        };
        refreshSummary.run();

        filterCombo.valueProperty().addListener((obs, oldVal, selectedType) -> {
            filteredAccounts.setPredicate(acc -> {
                if (selectedType == null || "ALL".equalsIgnoreCase(selectedType)) {
                    return true;
                }
                return selectedType.equalsIgnoreCase(acc.getAccountType());
            });
        });

        TableView<Account> table = new TableView<>(filteredAccounts);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPlaceholder(new Label("No accounts match the selected filter."));
        VBox.setVgrow(table, Priority.ALWAYS);

        TableColumn<Account, String> colNum = new TableColumn<>("Acct #");
        colNum.setCellValueFactory(new PropertyValueFactory<>("accountNumber"));
        colNum.setMinWidth(70);
        colNum.setPrefWidth(82);
        colNum.setMaxWidth(98);

        TableColumn<Account, String> colType = new TableColumn<>("Type");
        colType.setCellValueFactory(new PropertyValueFactory<>("accountType"));
        colType.setMinWidth(95);
        colType.setPrefWidth(115);
        colType.setMaxWidth(135);

        TableColumn<Account, String> colNormal = new TableColumn<>("Normal");
        colNormal.setMinWidth(75);
        colNormal.setPrefWidth(90);
        colNormal.setMaxWidth(105);
        colNormal.setCellValueFactory(
                cell -> new SimpleStringProperty(
                        TransactionValidator.getNormalBalanceForType(cell.getValue().getAccountType())));

        TableColumn<Account, String> colBal = new TableColumn<>("Balance");
        colBal.setMinWidth(110);
        colBal.setPrefWidth(130);
        colBal.setMaxWidth(155);
        colBal.setCellValueFactory(
                cell -> new SimpleStringProperty(AccountingService.formatCurrency(cell.getValue().getBalance())));
        colBal.setCellFactory(col -> createRightAlignedCell());

        TableColumn<Account, String> colName = new TableColumn<>("Account Name");
        colName.setCellValueFactory(new PropertyValueFactory<>("accountName"));
        colName.setMinWidth(180);
        colName.setMaxWidth(Double.MAX_VALUE);

        addColumns(table, colNum, colName, colType, colNormal, colBal);

        Label statusLabel = new Label();
        statusLabel.setWrapText(true);

        viewLedgerBtn.setOnAction(e -> {
            Account selectedAcc = table.getSelectionModel().getSelectedItem();
            if (selectedAcc == null) {
                setStatus(statusLabel, "Select an account row first to open its General Ledger.", true);
                return;
            }
            if (onViewInLedger != null) {
                onViewInLedger.accept(selectedAcc);
            }
        });

        editAcctBtn.setOnAction(e -> {
            Account selectedAcc = table.getSelectionModel().getSelectedItem();
            if (selectedAcc == null) {
                setStatus(statusLabel, "Select an account row first before clicking Edit Selected.", true);
                return;
            }

            Dialog<ButtonType> dialog = new Dialog<>();
            dialog.setTitle("Edit Account");
            dialog.setHeaderText("Update Account #" + selectedAcc.getAccountNumber());

            GridPane grid = new GridPane();
            grid.setHgap(10);
            grid.setVgap(10);
            grid.setPadding(new Insets(12));

            TextField editNumField = new TextField(selectedAcc.getAccountNumber());
            TextField editNameField = new TextField(selectedAcc.getAccountName());
            ComboBox<String> editTypeCombo = new ComboBox<>(
                    FXCollections.observableArrayList("ASSET", "LIABILITY", "EQUITY", "REVENUE", "EXPENSE"));
            editTypeCombo.setValue(selectedAcc.getAccountType());

            grid.addRow(0, new Label("Account #:"), editNumField);
            grid.addRow(1, new Label("Account Name:"), editNameField);
            grid.addRow(2, new Label("Account Type:"), editTypeCombo);

            dialog.getDialogPane().setContent(grid);
            dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

            Optional<ButtonType> result = dialog.showAndWait();
            if (result.isPresent() && result.get() == ButtonType.OK) {
                String err = accountingService.updateAccount(
                        selectedAcc.getId(),
                        editNumField.getText(),
                        editNameField.getText(),
                        editTypeCombo.getValue());
                if (err != null) {
                    setStatus(statusLabel, err, true);
                } else {
                    accountsMaster.setAll(accountingService.getAllAccounts());
                    refreshSummary.run();
                    setStatus(statusLabel, "Updated account '" + editNameField.getText().trim() + "'.", false);
                }
            }
        });

        Button deleteAccBtn = new Button("Delete Selected Account");
        deleteAccBtn.getStyleClass().add("danger-button");
        deleteAccBtn.setOnAction(e -> {
            Account selectedAcc = table.getSelectionModel().getSelectedItem();
            if (selectedAcc == null) {
                setStatus(statusLabel, "Select an account row first before clicking Delete.", true);
                return;
            }
            String error = accountingService.deleteAccountSafely(selectedAcc.getId());
            if (error != null) {
                setStatus(statusLabel, error, true);
            } else {
                setStatus(statusLabel, "Deleted account: " + selectedAcc.getAccountName(), false);
                accountsMaster.setAll(accountingService.getAllAccounts());
                refreshSummary.run();
            }
        });

        HBox addBox = new HBox(10);
        addBox.setAlignment(Pos.CENTER_LEFT);

        TextField numInput = new TextField();
        numInput.setPromptText("Account # (e.g., 1030)");
        numInput.setPrefWidth(155);

        TextField nameInput = new TextField();
        nameInput.setPromptText("Account Name (e.g., Equipment)");
        nameInput.setPrefWidth(220);
        HBox.setHgrow(nameInput, Priority.SOMETIMES);

        ComboBox<String> typeCombo = new ComboBox<>(
                FXCollections.observableArrayList("ASSET", "LIABILITY", "EQUITY", "REVENUE", "EXPENSE"));
        typeCombo.setPromptText("Account Type");
        typeCombo.setPrefWidth(155);

        Button addBtn = new Button("+ Add Account");
        addBtn.getStyleClass().add("action-button");

        Runnable addAccountAction = () -> {
            String error = accountingService.addAccount(numInput.getText(), nameInput.getText(), typeCombo.getValue());
            if (error != null) {
                setStatus(statusLabel, error, true);
            } else {
                setStatus(statusLabel, "Added account '" + nameInput.getText().trim() + "'.", false);
                accountsMaster.setAll(accountingService.getAllAccounts());
                refreshSummary.run();
                numInput.clear();
                nameInput.clear();
                typeCombo.getSelectionModel().clearSelection();
                typeCombo.setValue(null);
            }
        };

        addBtn.setOnAction(e -> addAccountAction.run());
        nameInput.setOnAction(e -> addAccountAction.run());

        addBox.getChildren().addAll(numInput, nameInput, typeCombo, addBtn, deleteAccBtn);

        Label addSectionLbl = new Label("Add or Manage Accounts:");
        addSectionLbl.getStyleClass().add("section-label");

        card.getChildren().addAll(topHeader, summaryStrip, table, addSectionLbl, addBox, statusLabel);
        wrapper.getChildren().add(card);
        return wrapper;
    }

    private VBox createGeneralJournalView() {
        VBox wrapper = new VBox(16);
        wrapper.setPadding(new Insets(10));
        wrapper.getStyleClass().add("content-canvas");

        VBox card = new VBox(14);
        card.getStyleClass().add("dashboard-card");
        VBox.setVgrow(card, Priority.ALWAYS);

        Label title = new Label("General Journal (Chronological Double-Entry Log)");
        title.getStyleClass().add("page-title");

        Label subtitle = new Label("Each journal entry shows paired Debit and Credit lines in chronological order.");
        subtitle.getStyleClass().add("page-subtitle");

        ListView<Node> journalListView = new ListView<>();
        journalListView
                .setPlaceholder(new Label("No journal entries recorded yet. Post a transaction to view entries here."));
        VBox.setVgrow(journalListView, Priority.ALWAYS);

        List<Transaction> transactions = accountingService.getAllTransactions();
        for (Transaction tx : transactions) {
            VBox entryCard = new VBox(8);
            entryCard.getStyleClass().add("guide-card");

            Label header = new Label(
                    String.format("Entry #%d  |  Date: %s  |  %s", tx.getId(), tx.getDate(), tx.getDescription()));
            header.getStyleClass().add("section-label");
            entryCard.getChildren().add(header);

            for (TransactionLine line : tx.getLines()) {
                boolean isDebit = "DEBIT".equalsIgnoreCase(line.getType());

                HBox lineRow = new HBox(10);
                lineRow.setAlignment(Pos.CENTER_LEFT);
                lineRow.setMaxWidth(Double.MAX_VALUE);
                if (!isDebit) {
                    lineRow.setPadding(new Insets(0, 0, 0, 22));
                }

                Label typeBadge = new Label(line.getType().toUpperCase());
                typeBadge.setMinWidth(66);
                typeBadge.setPrefWidth(66);
                typeBadge.setAlignment(Pos.CENTER);
                typeBadge.setStyle(isDebit
                        ? "-fx-background-color: #DBEAFE; -fx-text-fill: #1D4ED8; -fx-font-weight: bold; -fx-font-size: 11px; -fx-padding: 2 7; -fx-background-radius: 5;"
                        : "-fx-background-color: #DCFCE7; -fx-text-fill: #15803D; -fx-font-weight: bold; -fx-font-size: 11px; -fx-padding: 2 7; -fx-background-radius: 5;");

                Label acctLbl = new Label(line.getAccountName());
                acctLbl.setStyle(isDebit
                        ? "-fx-text-fill: #1E293B; -fx-font-weight: bold;"
                        : "-fx-text-fill: #334155; -fx-font-weight: bold;");

                Region flexGap = new Region();
                HBox.setHgrow(flexGap, Priority.ALWAYS);

                Label amtLbl = new Label(AccountingService.formatCurrency(line.getAmount()));
                amtLbl.setMinWidth(140);
                amtLbl.setPrefWidth(140);
                amtLbl.setAlignment(Pos.CENTER_RIGHT);
                amtLbl.setStyle(isDebit
                        ? "-fx-text-fill: #1D4ED8; -fx-font-family: Consolas, monospace; -fx-font-weight: bold;"
                        : "-fx-text-fill: #15803D; -fx-font-family: Consolas, monospace; -fx-font-weight: bold;");

                lineRow.getChildren().addAll(typeBadge, acctLbl, flexGap, amtLbl);
                entryCard.getChildren().add(lineRow);
            }
            journalListView.getItems().add(entryCard);
        }

        card.getChildren().addAll(title, subtitle, journalListView);
        wrapper.getChildren().add(card);
        return wrapper;
    }

    private VBox createGeneralLedgerView(Account preselectedAccount) {
        VBox wrapper = new VBox(16);
        wrapper.setPadding(new Insets(10));
        wrapper.getStyleClass().add("content-canvas");

        VBox card = new VBox(14);
        card.getStyleClass().add("dashboard-card");
        VBox.setVgrow(card, Priority.ALWAYS);

        Label title = new Label("General Ledger - Account Activity & Running Balances");
        title.getStyleClass().add("page-title");

        Label subtitle = new Label(
                "Select an account to inspect its running balance, totals, and chronological postings.");
        subtitle.getStyleClass().add("page-subtitle");

        ComboBox<Account> accountSelect = createAccountComboBox();
        accountSelect.setPromptText("Select an Account to view ledger...");
        accountSelect.setPrefWidth(360);

        Button exportBtn = new Button("Export Ledger (.txt/.csv)");
        exportBtn.getStyleClass().add("secondary-button");

        TextArea ledgerOutput = new TextArea();
        ledgerOutput.setEditable(false);
        ledgerOutput.setWrapText(false);
        ledgerOutput.getStyleClass().add("report-area");
        VBox.setVgrow(ledgerOutput, Priority.ALWAYS);

        Label statusLabel = new Label();
        statusLabel.setWrapText(true);

        Runnable loadSelectedLedger = () -> {
            Account acc = accountSelect.getValue();
            if (acc == null) {
                ledgerOutput.setText("Select an account from the dropdown above to inspect its ledger.");
                return;
            }
            Account freshAcc = accountingService.getAccountById(acc.getId());
            if (freshAcc == null) {
                ledgerOutput.setText("Selected account could not be found.");
                return;
            }
            ledgerOutput.setText(reportService.buildLedgerReport(freshAcc));
        };

        accountSelect.setOnAction(e -> loadSelectedLedger.run());

        exportBtn.setOnAction(e -> {
            Account acc = accountSelect.getValue();
            Account freshAcc = acc != null ? accountingService.getAccountById(acc.getId()) : null;
            String fileName = freshAcc != null
                    ? "ledger_" + freshAcc.getAccountNumber() + ".txt"
                    : "general_ledger.txt";
            try {
                File saved = ReportExporter.exportReportWithCsvSupport(
                        wrapper.getScene() != null ? wrapper.getScene().getWindow() : null,
                        fileName,
                        ledgerOutput.getText(),
                        reportService.buildLedgerCsvRows(freshAcc));
                if (saved != null) {
                    setStatus(statusLabel, "Exported ledger report to: " + saved.getAbsolutePath(), false);
                }
            } catch (IOException ex) {
                setStatus(statusLabel, "Failed to export ledger: " + ex.getMessage(), true);
            }
        });

        if (!accountSelect.getItems().isEmpty()) {
            if (preselectedAccount != null) {
                accountSelect.getItems().stream()
                        .filter(a -> a.getId() == preselectedAccount.getId())
                        .findFirst()
                        .ifPresentOrElse(accountSelect::setValue,
                                () -> accountSelect.getSelectionModel().selectFirst());
            } else {
                accountSelect.getSelectionModel().selectFirst();
            }
            loadSelectedLedger.run();
        }

        Label filterLbl = new Label("Filter Account:");
        filterLbl.getStyleClass().add("section-label");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox selectBox = new HBox(10, filterLbl, accountSelect, spacer, exportBtn);
        selectBox.setAlignment(Pos.CENTER_LEFT);

        card.getChildren().addAll(title, subtitle, selectBox, ledgerOutput, statusLabel);
        wrapper.getChildren().add(card);
        return wrapper;
    }

    private VBox createBalanceSheetView() {
        VBox wrapper = new VBox(16);
        wrapper.setPadding(new Insets(10));
        wrapper.getStyleClass().add("content-canvas");

        VBox card = new VBox(14);
        card.getStyleClass().add("dashboard-card");
        VBox.setVgrow(card, Priority.ALWAYS);

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);

        VBox titleBox = new VBox(4);
        Label title = new Label("Financial Statements & Trial Balance");
        title.getStyleClass().add("page-title");
        Label subtitle = new Label(
                "Verifies Assets = Liabilities + Total Equity and Trial Balance Debit/Credit equality.");
        subtitle.getStyleClass().add("page-subtitle");
        titleBox.getChildren().addAll(title, subtitle);
        HBox.setHgrow(titleBox, Priority.ALWAYS);

        ComboBox<String> reportModeCombo = new ComboBox<>(
                FXCollections.observableArrayList("Income Statement & Balance Sheet", "Trial Balance"));
        reportModeCombo.getSelectionModel().selectFirst();
        reportModeCombo.setPrefWidth(290);

        Button closePeriodBtn = new Button("Close Net Income to Equity");
        closePeriodBtn.getStyleClass().add("secondary-button");

        Button exportBtn = new Button("Save Report (.txt/.csv)");
        exportBtn.getStyleClass().add("secondary-button");

        Button refreshBtn = new Button("Refresh");
        refreshBtn.getStyleClass().add("action-button");

        header.getChildren().addAll(titleBox, reportModeCombo, closePeriodBtn, exportBtn, refreshBtn);

        TextArea reportArea = new TextArea();
        reportArea.setEditable(false);
        reportArea.setWrapText(false);
        reportArea.getStyleClass().add("report-area");
        VBox.setVgrow(reportArea, Priority.ALWAYS);

        Label statusLabel = new Label();
        statusLabel.setWrapText(true);

        Runnable generateReport = () -> {
            String mode = reportModeCombo.getValue();
            if ("Trial Balance".equals(mode)) {
                reportArea.setText(reportService.buildTrialBalanceReport());
            } else {
                reportArea.setText(reportService.buildFinancialStatementsReport());
            }
        };

        generateReport.run();
        reportModeCombo.setOnAction(e -> generateReport.run());

        refreshBtn.setOnAction(e -> {
            accountingService.reconcileAccountBalances();
            generateReport.run();
            setStatus(statusLabel, "Balances reconciled and report refreshed.", false);
        });

        closePeriodBtn.setOnAction(e -> {
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
            confirm.setTitle("Close Period Net Income");
            confirm.setHeaderText("Post period-end closing entry to Equity?");
            confirm.setContentText(
                    "This closes active Revenue and Expense balances into Owner's Equity as a balanced journal entry (which can still be reversed in Transaction History).");
            Optional<ButtonType> choice = confirm.showAndWait();
            if (choice.isPresent() && choice.get() == ButtonType.OK) {
                String err = accountingService.closePeriodNetIncomeToEquity(LocalDate.now());
                if (err != null) {
                    setStatus(statusLabel, err, true);
                } else {
                    accountingService.reconcileAccountBalances();
                    generateReport.run();
                    setStatus(statusLabel, "Period closing entry posted and statements updated.", false);
                }
            }
        });

        exportBtn.setOnAction(e -> {
            boolean isTrial = "Trial Balance".equals(reportModeCombo.getValue());
            String defaultName = isTrial ? "trial_balance.txt" : "financial_statements.txt";
            List<String[]> csvRows = isTrial
                    ? reportService.buildTrialBalanceCsvRows()
                    : reportService.buildFinancialStatementsCsvRows();
            try {
                File saved = ReportExporter.exportReportWithCsvSupport(
                        wrapper.getScene() != null ? wrapper.getScene().getWindow() : null,
                        defaultName,
                        reportArea.getText(),
                        csvRows);
                if (saved != null) {
                    setStatus(statusLabel, "Saved report to: " + saved.getAbsolutePath(), false);
                }
            } catch (IOException ex) {
                setStatus(statusLabel, "Error saving report: " + ex.getMessage(), true);
            }
        });

        card.getChildren().addAll(header, reportArea, statusLabel);
        wrapper.getChildren().add(card);
        return wrapper;
    }

    private static <S> TableCell<S, String> createRightAlignedCell() {
        return new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(item);
                }
                setAlignment(Pos.CENTER_RIGHT);
            }
        };
    }

    @SafeVarargs
    private static <S> void addColumns(TableView<S> table, TableColumn<S, ?>... cols) {
        table.getColumns().addAll(cols);
    }

    private ComboBox<Account> createAccountComboBox() {
        ComboBox<Account> combo = new ComboBox<>();
        combo.setItems(FXCollections.observableArrayList(accountingService.getAllAccounts()));
        combo.setCellFactory(param -> new ListCell<>() {
            @Override
            protected void updateItem(Account item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(String.format("[%s] %s (%s)",
                            item.getAccountNumber(), item.getAccountName(), item.getAccountType()));
                }
            }
        });
        combo.setConverter(new StringConverter<>() {
            @Override
            public String toString(Account item) {
                return item == null ? ""
                        : String.format("[%s] %s (%s)",
                                item.getAccountNumber(), item.getAccountName(), item.getAccountType());
            }

            @Override
            public Account fromString(String string) {
                return null;
            }
        });
        return combo;
    }

    private void setStatus(Label label, String message, boolean isError) {
        label.setText(message);
        label.getStyleClass().removeAll("status-success", "status-error");
        label.getStyleClass().add(isError ? "status-error" : "status-success");
    }

    public static void main(String[] args) {
        launch(args);
    }
}