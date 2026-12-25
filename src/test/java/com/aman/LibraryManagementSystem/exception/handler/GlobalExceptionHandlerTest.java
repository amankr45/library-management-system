package com.aman.LibraryManagementSystem.exception.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aman.LibraryManagementSystem.enums.MemberStatus;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.exception.DomainException;
import com.aman.LibraryManagementSystem.exception.ResourceInUseException;
import com.aman.LibraryManagementSystem.exception.book.BookNotFoundException;
import com.aman.LibraryManagementSystem.exception.book.DuplicateBookException;
import com.aman.LibraryManagementSystem.exception.fine.FineAlreadySettledException;
import com.aman.LibraryManagementSystem.exception.fine.FineNotFoundException;
import com.aman.LibraryManagementSystem.exception.issue.BookAlreadyIssuedException;
import com.aman.LibraryManagementSystem.exception.issue.BookAlreadyReturnedException;
import com.aman.LibraryManagementSystem.exception.issue.BookIssueNotFoundException;
import com.aman.LibraryManagementSystem.exception.issue.BorrowingLimitExceededException;
import com.aman.LibraryManagementSystem.exception.issue.RenewalNotAllowedException;
import com.aman.LibraryManagementSystem.exception.member.DuplicateMemberException;
import com.aman.LibraryManagementSystem.exception.member.MemberNotActiveException;
import com.aman.LibraryManagementSystem.exception.member.MemberNotFoundException;
import com.aman.LibraryManagementSystem.exception.policy.CirculationPolicyNotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;
    private Supplier<RuntimeException> exceptionToThrow;

    @BeforeEach
    void setUp() {
        mockMvc =
                MockMvcBuilders.standaloneSetup(new TestController())
                        .setControllerAdvice(new GlobalExceptionHandler())
                        .build();
    }

    @ParameterizedTest
    @MethodSource("domainExceptions")
    void shouldMapDomainExceptionsToExpectedHttpStatusAndErrorResponse(
            DomainException exception, HttpStatus expectedStatus, String expectedMessage)
            throws Exception {
        assertInstanceOf(RuntimeException.class, exception);
        assertEquals(expectedStatus, exception.getStatus());
        assertEquals(expectedMessage, exception.getMessage());

        exceptionToThrow = () -> exception;

        mockMvc.perform(get("/test/domain-error"))
                .andExpect(status().is(expectedStatus.value()))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.status").value(expectedStatus.value()))
                .andExpect(jsonPath("$.error").value(expectedStatus.getReasonPhrase()))
                .andExpect(jsonPath("$.message").value(expectedMessage))
                .andExpect(jsonPath("$.path").value("/test/domain-error"));
    }

    @Test
    void shouldHandleNewDomainExceptionSubclassesAutomatically() throws Exception {
        DomainException customException = new CustomDomainException("Custom domain rule violated");
        exceptionToThrow = () -> customException;

        mockMvc.perform(get("/test/domain-error"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.status").value(410))
                .andExpect(jsonPath("$.error").value(HttpStatus.GONE.getReasonPhrase()))
                .andExpect(jsonPath("$.message").value("Custom domain rule violated"))
                .andExpect(jsonPath("$.path").value("/test/domain-error"));
    }

    @Test
    void shouldRejectNullHttpStatusInDomainException() {
        assertThrows(
                NullPointerException.class, () -> new NullStatusDomainException("Null status"));
    }

    @Test
    void shouldKeepValidationExceptionHandlingUnchanged() throws Exception {
        mockMvc.perform(
                        post("/test/validate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\": \"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.path").value("/test/validate"))
                .andExpect(jsonPath("$.fieldErrors.name").value("Name is required"));
    }

    @Test
    void shouldSanitizeInvalidDataAccessApiUsageExceptionMessage() throws Exception {
        IllegalArgumentException rootCause =
                new IllegalArgumentException(
                        "Could not resolve attribute 'secretColumn' of"
                                + " 'com.aman.LibraryManagementSystem.entity.Book'");
        exceptionToThrow =
                () ->
                        new InvalidDataAccessApiUsageException(
                                "org.hibernate.query.SemanticException: " + rootCause.getMessage(),
                                rootCause);

        mockMvc.perform(get("/test/domain-error"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Invalid query or request parameter."))
                .andExpect(jsonPath("$.path").value("/test/domain-error"));
    }

    @Test
    void shouldSanitizeDataIntegrityViolationExceptionMessage() throws Exception {
        exceptionToThrow =
                () ->
                        new DataIntegrityViolationException(
                                "could not execute statement [insert into book_copies (barcode)"
                                        + " values (?)]");

        mockMvc.perform(get("/test/domain-error"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(
                        jsonPath("$.message")
                                .value(
                                        "Request conflicts with existing data or database"
                                                + " constraints."))
                .andExpect(jsonPath("$.path").value("/test/domain-error"));
    }

    private static Stream<Arguments> domainExceptions() {
        return Stream.of(
                Arguments.of(
                        new BookNotFoundException(42L),
                        HttpStatus.NOT_FOUND,
                        "Book not found : 42"),
                Arguments.of(
                        new MemberNotFoundException(7L),
                        HttpStatus.NOT_FOUND,
                        "Member not found with id : 7"),
                Arguments.of(
                        new BookIssueNotFoundException(99L),
                        HttpStatus.NOT_FOUND,
                        "Book issue not found with id : 99"),
                Arguments.of(
                        new DuplicateBookException("ISBN already exists"),
                        HttpStatus.CONFLICT,
                        "ISBN already exists"),
                Arguments.of(
                        new DuplicateMemberException("aman@test.com"),
                        HttpStatus.CONFLICT,
                        "Member with 'aman@test.com' already exists."),
                Arguments.of(
                        new BookAlreadyIssuedException("Book is already issued"),
                        HttpStatus.CONFLICT,
                        "Book is already issued"),
                Arguments.of(
                        new BookAlreadyReturnedException("Book is already returned"),
                        HttpStatus.CONFLICT,
                        "Book is already returned"),
                Arguments.of(
                        new MemberNotActiveException(5L, MemberStatus.SUSPENDED),
                        HttpStatus.CONFLICT,
                        "Member with id : 5 is not active (current status: SUSPENDED)"),
                Arguments.of(
                        new MemberNotActiveException("Member is suspended"),
                        HttpStatus.CONFLICT,
                        "Member is suspended"),
                Arguments.of(
                        new BorrowingLimitExceededException("Borrowing limit reached"),
                        HttpStatus.CONFLICT,
                        "Borrowing limit reached"),
                Arguments.of(
                        new RenewalNotAllowedException("Renewal limit reached"),
                        HttpStatus.CONFLICT,
                        "Renewal limit reached"),
                Arguments.of(
                        new CirculationPolicyNotFoundException(MembershipType.STUDENT),
                        HttpStatus.NOT_FOUND,
                        "Circulation policy not found for membership type : STUDENT"),
                Arguments.of(
                        new FineNotFoundException(11L),
                        HttpStatus.NOT_FOUND,
                        "Fine not found with id : 11"),
                Arguments.of(
                        new FineAlreadySettledException("Fine already paid"),
                        HttpStatus.CONFLICT,
                        "Fine already paid"),
                Arguments.of(
                        new ResourceInUseException("Resource is in use"),
                        HttpStatus.CONFLICT,
                        "Resource is in use"));
    }

    private static class CustomDomainException extends DomainException {
        CustomDomainException(String message) {
            super(HttpStatus.GONE, message);
        }
    }

    private static class NullStatusDomainException extends DomainException {
        NullStatusDomainException(String message) {
            super(null, message);
        }
    }

    @RestController
    private class TestController {

        @GetMapping("/test/domain-error")
        String triggerDomainError() {
            throw exceptionToThrow.get();
        }

        @PostMapping("/test/validate")
        String validate(@Valid @RequestBody ValidationPayload payload) {
            return payload.name;
        }
    }

    private static class ValidationPayload {
        @NotBlank(message = "Name is required")
        public String name;
    }
}
