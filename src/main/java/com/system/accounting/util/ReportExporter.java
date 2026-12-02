package com.system.accounting.util;

import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;

public class ReportExporter {

    public static File exportTextReport(Window ownerWindow, String suggestedFileName, String content)
            throws IOException {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Export Accounting Report");
        fileChooser.setInitialFileName(suggestedFileName);
        fileChooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Text Report (*.txt)", "*.txt"),
                new FileChooser.ExtensionFilter("CSV File (*.csv)", "*.csv"));

        File targetFile = fileChooser.showSaveDialog(ownerWindow);
        if (targetFile == null) {
            return null;
        }

        Files.writeString(targetFile.toPath(), content != null ? content : "", StandardCharsets.UTF_8);
        return targetFile;
    }

    public static File exportReportWithCsvSupport(
            Window ownerWindow,
            String suggestedTxtName,
            String textContent,
            List<String[]> csvRows) throws IOException {

        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Export Accounting Report");
        fileChooser.setInitialFileName(suggestedTxtName);
        fileChooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Text Report (*.txt)", "*.txt"),
                new FileChooser.ExtensionFilter("CSV File (*.csv)", "*.csv"));

        File targetFile = fileChooser.showSaveDialog(ownerWindow);
        if (targetFile == null) {
            return null;
        }

        boolean isCsv = targetFile.getName().toLowerCase(Locale.ROOT).endsWith(".csv");
        String output = isCsv
                ? toCsvString(csvRows)
                : (textContent != null ? textContent : "");

        Files.writeString(targetFile.toPath(), output, StandardCharsets.UTF_8);
        return targetFile;
    }

    public static String toCsvString(List<String[]> rows) {
        if (rows == null || rows.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String[] row : rows) {
            if (row == null) {
                continue;
            }
            for (int i = 0; i < row.length; i++) {
                if (i > 0) {
                    sb.append(',');
                }
                sb.append(escapeCsv(row[i]));
            }
            sb.append("\r\n");
        }
        return sb.toString();
    }

    private static String escapeCsv(String field) {
        if (field == null) {
            return "";
        }
        boolean needsQuotes = field.indexOf(',') >= 0
                || field.indexOf('"') >= 0
                || field.indexOf('\n') >= 0
                || field.indexOf('\r') >= 0;
        String escaped = field.replace("\"", "\"\"");
        return needsQuotes ? "\"" + escaped + "\"" : escaped;
    }
}