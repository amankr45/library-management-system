package com.aman.LibraryManagementSystem.validation;

import static org.assertj.core.api.Assertions.assertThat;

import com.aman.LibraryManagementSystem.dto.request.BookRequest;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.util.InputSanitizer;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.text.Normalizer;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class IsbnValidatorAndSanitizerTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void shouldNormalizeIsbnStrippingHyphensSpacesAndUppercasingTrailingX() {
        assertThat(InputSanitizer.normalizeIsbn("0-8044-2957-x")).isEqualTo("080442957X");
        assertThat(InputSanitizer.normalizeIsbn(" 0 8044 2957 X ")).isEqualTo("080442957X");
        assertThat(InputSanitizer.normalizeIsbn("978-0-13-235088-4")).isEqualTo("9780132350884");
        assertThat(InputSanitizer.normalizeIsbn(null)).isNull();
    }

    @Test
    void shouldAcceptValidIsbn10WithCheckDigitXAndLowercaseX() {
        assertThat(IsbnValidator.isValidIsbn("0-8044-2957-X")).isTrue();
        assertThat(IsbnValidator.isValidIsbn("0-8044-2957-x")).isTrue();
        assertThat(IsbnValidator.isValidIsbn("0 8044 2957 x")).isTrue();
        assertThat(IsbnValidator.isValidIsbn("080442957X")).isTrue();
        assertThat(IsbnValidator.isValidIsbn("0-306-40615-2")).isTrue();
    }

    @Test
    void shouldRejectInvalidIsbn10CheckDigit() {
        assertThat(IsbnValidator.isValidIsbn("0-8044-2957-9")).isFalse();
        assertThat(IsbnValidator.isValidIsbn("0-8044-2957-0")).isFalse();
        assertThat(IsbnValidator.isValidIsbn("0-306-40615-X")).isFalse();
        assertThat(IsbnValidator.isValidIsbn("X804429570")).isFalse();
    }

    @Test
    void shouldAcceptValidIsbn13AndRejectInvalidIsbn13() {
        assertThat(IsbnValidator.isValidIsbn("9780132350884")).isTrue();
        assertThat(IsbnValidator.isValidIsbn("978-0-13-235088-4")).isTrue();
        assertThat(IsbnValidator.isValidIsbn("978 0 13 468599 1")).isTrue();

        assertThat(IsbnValidator.isValidIsbn("9780132350885")).isFalse();
        assertThat(IsbnValidator.isValidIsbn("1234567890123")).isFalse();
        assertThat(IsbnValidator.isValidIsbn("invalid")).isFalse();
    }

    @Test
    void shouldValidateBookRequestWithIsbn10XAndUnicodeOrCommaSeparatedAuthors() {
        BookRequest unicodeRequest = new BookRequest();
        unicodeRequest.setTitle("One Hundred Years of Solitude");
        unicodeRequest.setAuthor("Gabriel García Márquez");
        unicodeRequest.setIsbn("0-8044-2957-X");
        unicodeRequest.setCategory(BookCategory.FICTION);

        Set<ConstraintViolation<BookRequest>> unicodeViolations =
                validator.validate(unicodeRequest);
        assertThat(unicodeViolations).isEmpty();

        // NFD decomposed combining marks
        BookRequest nfdRequest = new BookRequest();
        nfdRequest.setTitle("One Hundred Years of Solitude");
        nfdRequest.setAuthor(Normalizer.normalize("Gabriel García Márquez", Normalizer.Form.NFD));
        nfdRequest.setIsbn("0-8044-2957-x");
        nfdRequest.setCategory(BookCategory.FICTION);

        assertThat(validator.validate(nfdRequest)).isEmpty();

        // Comma-separated co-authors
        BookRequest coAuthorRequest = new BookRequest();
        coAuthorRequest.setTitle("Design Patterns");
        coAuthorRequest.setAuthor("Erich Gamma, Richard Helm, Ralph Johnson, John Vlissides");
        coAuthorRequest.setIsbn("978-0-201-63361-0");
        coAuthorRequest.setCategory(BookCategory.PROGRAMMING);

        assertThat(validator.validate(coAuthorRequest)).isEmpty();
    }

    @Test
    void shouldRejectBookRequestWithInvalidAuthorCharacters() {
        BookRequest request = new BookRequest();
        request.setTitle("Clean Code");
        request.setAuthor("Robert Martin 123!");
        request.setIsbn("9780132350884");
        request.setCategory(BookCategory.PROGRAMMING);

        Set<ConstraintViolation<BookRequest>> violations = validator.validate(request);
        assertThat(violations)
                .extracting(ConstraintViolation::getMessage)
                .contains("Author name contains invalid characters");
    }
}
