package com.aman.LibraryManagementSystem.validation;

import com.aman.LibraryManagementSystem.util.InputSanitizer;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class IsbnValidator implements ConstraintValidator<ValidIsbn, String> {

    @Override
    public boolean isValid(String isbn, ConstraintValidatorContext context) {
        if (isbn == null || isbn.isBlank()) {
            return true;
        }
        return isValidIsbn(isbn);
    }

    public static boolean isValidIsbn(String isbn) {
        if (isbn == null || isbn.isBlank()) {
            return false;
        }
        String cleaned = InputSanitizer.normalizeIsbn(isbn);
        if (cleaned.length() == 10) {
            return isValidIsbn10(cleaned);
        }
        if (cleaned.length() == 13) {
            return isValidIsbn13(cleaned);
        }
        return false;
    }

    private static boolean isValidIsbn10(String isbn10) {
        if (!isbn10.matches("\\d{9}[\\dX]")) {
            return false;
        }
        int sum = 0;
        for (int i = 0; i < 9; i++) {
            sum += (isbn10.charAt(i) - '0') * (10 - i);
        }
        char last = isbn10.charAt(9);
        sum += (last == 'X') ? 10 : (last - '0');
        return sum % 11 == 0;
    }

    private static boolean isValidIsbn13(String isbn13) {
        if (!isbn13.matches("\\d{13}")) {
            return false;
        }
        int sum = 0;
        for (int i = 0; i < 13; i++) {
            int digit = isbn13.charAt(i) - '0';
            sum += (i % 2 == 0) ? digit : digit * 3;
        }
        return sum % 10 == 0;
    }
}
