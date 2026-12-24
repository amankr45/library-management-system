package com.aman.LibraryManagementSystem.util;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight RFC 4180 compliant CSV parser supporting UTF-8 BOM, quoted fields, embedded commas,
 * escaped quotes (""), and 1-based line number tracking.
 */
public final class CsvParser {

    private CsvParser() {}

    public record CsvRow(int lineNumber, List<String> fields) {}

    public static List<CsvRow> parse(InputStream inputStream, int maxDataRows) throws IOException {
        List<CsvRow> rows = new ArrayList<>();
        try (BufferedReader reader =
                new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String line;
            int lineNumber = 0;
            boolean headerSeen = false;
            int dataRowCount = 0;

            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (lineNumber == 1 && !line.isEmpty() && line.charAt(0) == '\uFEFF') {
                    line = line.substring(1);
                }
                if (line.isBlank()) {
                    continue;
                }
                List<String> fields = parseLine(line);
                if (!headerSeen) {
                    headerSeen = true;
                    rows.add(new CsvRow(lineNumber, fields));
                } else {
                    dataRowCount++;
                    if (dataRowCount > maxDataRows) {
                        throw new RowLimitExceededException(maxDataRows);
                    }
                    rows.add(new CsvRow(lineNumber, fields));
                }
            }
        }
        return rows;
    }

    public static List<String> parseLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;

        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(ch);
                }
            } else {
                if (ch == '"') {
                    inQuotes = true;
                } else if (ch == ',') {
                    fields.add(current.toString().trim());
                    current.setLength(0);
                } else {
                    current.append(ch);
                }
            }
        }
        fields.add(current.toString().trim());
        return fields;
    }

    public static class RowLimitExceededException extends RuntimeException {
        private final int maxRows;

        public RowLimitExceededException(int maxRows) {
            super("CSV import exceeds maximum allowed row limit of " + maxRows);
            this.maxRows = maxRows;
        }

        public int getMaxRows() {
            return maxRows;
        }
    }
}
