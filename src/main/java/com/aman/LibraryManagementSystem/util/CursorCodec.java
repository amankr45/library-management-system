package com.aman.LibraryManagementSystem.util;

import com.aman.LibraryManagementSystem.exception.pagination.InvalidCursorException;
import com.aman.LibraryManagementSystem.exception.pagination.InvalidPaginationParameterException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.Objects;

public final class CursorCodec {

    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 100;

    private static final int MAX_CURSOR_LENGTH = 256;
    private static final String BOOK_ISSUE_PREFIX = "bi";
    private static final String MEMBER_PREFIX = "m";
    private static final String SEPARATOR = ":";

    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder URL_DECODER = Base64.getUrlDecoder();

    private CursorCodec() {}

    public record BookIssueCursor(LocalDate issueDate, Long id) {}

    public static int resolveLimit(Integer limit) {
        if (limit == null) {
            return DEFAULT_LIMIT;
        }
        if (limit < 1) {
            throw new InvalidPaginationParameterException("Limit must be a positive integer.");
        }
        return Math.min(limit, MAX_LIMIT);
    }

    public static String encodeBookIssueCursor(LocalDate issueDate, Long id) {
        Objects.requireNonNull(issueDate, "issueDate must not be null");
        Objects.requireNonNull(id, "id must not be null");
        String payload = BOOK_ISSUE_PREFIX + SEPARATOR + issueDate + SEPARATOR + id;
        return URL_ENCODER.encodeToString(payload.getBytes(StandardCharsets.UTF_8));
    }

    public static BookIssueCursor decodeBookIssueCursor(String cursor) {
        String decoded = decodeRaw(cursor);
        String[] parts = decoded.split(SEPARATOR, -1);
        if (parts.length != 3 || !BOOK_ISSUE_PREFIX.equals(parts[0])) {
            throw new InvalidCursorException("Invalid cursor token.");
        }

        LocalDate issueDate;
        try {
            issueDate = LocalDate.parse(parts[1]);
        } catch (DateTimeParseException ex) {
            throw new InvalidCursorException("Invalid cursor token.");
        }

        Long id = parsePositiveId(parts[2]);
        return new BookIssueCursor(issueDate, id);
    }

    public static String encodeMemberCursor(Long id) {
        Objects.requireNonNull(id, "id must not be null");
        String payload = MEMBER_PREFIX + SEPARATOR + id;
        return URL_ENCODER.encodeToString(payload.getBytes(StandardCharsets.UTF_8));
    }

    public static Long decodeMemberCursor(String cursor) {
        String decoded = decodeRaw(cursor);
        String[] parts = decoded.split(SEPARATOR, -1);
        if (parts.length != 2 || !MEMBER_PREFIX.equals(parts[0])) {
            throw new InvalidCursorException("Invalid cursor token.");
        }
        return parsePositiveId(parts[1]);
    }

    private static String decodeRaw(String cursor) {
        if (cursor == null || cursor.isBlank() || cursor.length() > MAX_CURSOR_LENGTH) {
            throw new InvalidCursorException("Invalid cursor token.");
        }

        // Reject whitespace or padding characters to enforce canonical URL-safe Base64
        for (int i = 0; i < cursor.length(); i++) {
            char ch = cursor.charAt(i);
            boolean validChar =
                    (ch >= 'A' && ch <= 'Z')
                            || (ch >= 'a' && ch <= 'z')
                            || (ch >= '0' && ch <= '9')
                            || ch == '-'
                            || ch == '_';
            if (!validChar) {
                throw new InvalidCursorException("Invalid cursor token.");
            }
        }

        try {
            byte[] bytes = URL_DECODER.decode(cursor);
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            throw new InvalidCursorException("Invalid cursor token.");
        }
    }

    private static Long parsePositiveId(String rawId) {
        try {
            long id = Long.parseLong(rawId);
            if (id <= 0) {
                throw new InvalidCursorException("Invalid cursor token.");
            }
            return id;
        } catch (NumberFormatException ex) {
            throw new InvalidCursorException("Invalid cursor token.");
        }
    }
}
