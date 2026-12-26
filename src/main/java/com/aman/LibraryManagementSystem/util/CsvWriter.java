package com.aman.LibraryManagementSystem.util;

import java.io.IOException;
import java.io.Writer;
import java.util.Arrays;
import java.util.List;

/** Lightweight RFC 4180 compliant CSV writer with CSV formula injection neutralization. */
public final class CsvWriter {

    private static final String CRLF = "\r\n";

    private CsvWriter() {}

    public static void writeRow(Writer writer, List<String> fields) throws IOException {
        writer.write(formatRow(fields));
        writer.write(CRLF);
    }

    public static void writeRow(Writer writer, String... fields) throws IOException {
        writer.write(formatRow(fields == null ? List.of() : Arrays.asList(fields)));
        writer.write(CRLF);
    }

    public static String formatRow(List<String> fields) {
        if (fields == null || fields.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fields.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(formatField(fields.get(i)));
        }
        return sb.toString();
    }

    public static String formatField(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }

        String sanitized = neutralizeFormula(value);
        if (needsQuoting(sanitized)) {
            StringBuilder quoted = new StringBuilder(sanitized.length() + 2);
            quoted.append('"');
            for (int i = 0; i < sanitized.length(); i++) {
                char ch = sanitized.charAt(i);
                if (ch == '"') {
                    quoted.append("\"\"");
                } else {
                    quoted.append(ch);
                }
            }
            quoted.append('"');
            return quoted.toString();
        }
        return sanitized;
    }

    private static String neutralizeFormula(String value) {
        char first = value.charAt(0);
        if (first == '='
                || first == '+'
                || first == '-'
                || first == '@'
                || first == '\t'
                || first == '\r') {
            return "'" + value;
        }
        return value;
    }

    private static boolean needsQuoting(String value) {
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == ',' || ch == '"' || ch == '\n' || ch == '\r') {
                return true;
            }
        }
        return false;
    }
}
