package com.aman.LibraryManagementSystem.exception.handler;

import com.aman.LibraryManagementSystem.dto.error.ErrorResponse;
import com.aman.LibraryManagementSystem.exception.book.BookNotFoundException;
import com.aman.LibraryManagementSystem.exception.book.DuplicateBookException;
import com.aman.LibraryManagementSystem.exception.issue.BookAlreadyIssuedException;
import com.aman.LibraryManagementSystem.exception.issue.BookAlreadyReturnedException;
import com.aman.LibraryManagementSystem.exception.issue.BookIssueNotFoundException;
import com.aman.LibraryManagementSystem.exception.member.DuplicateMemberException;
import com.aman.LibraryManagementSystem.exception.member.MemberNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler({
            BookNotFoundException.class,
            MemberNotFoundException.class,
            BookIssueNotFoundException.class
    })
    public ResponseEntity<ErrorResponse> handleNotFoundException(
            RuntimeException exception,
            HttpServletRequest request
    ) {
        return buildErrorResponseEntity(
                HttpStatus.NOT_FOUND,
                exception,
                request
        );
    }

    @ExceptionHandler({
            DuplicateBookException.class,
            DuplicateMemberException.class,
            BookAlreadyIssuedException.class,
            BookAlreadyReturnedException.class
    })
    public ResponseEntity<ErrorResponse> handleConflictException(
            RuntimeException exception,
            HttpServletRequest request
    ) {
        return buildErrorResponseEntity(
                HttpStatus.CONFLICT,
                exception,
                request
        );
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationException(
            MethodArgumentNotValidException exception,
            HttpServletRequest request
    ) {
        Map<String, String> fieldErrors = new HashMap<>();

        exception.getBindingResult()
                .getFieldErrors()
                .forEach(error -> {

                    String field = error.getField();
                    String errorCode = error.getCode();

                    String existingError =
                            fieldErrors.get(field);

                    if (existingError == null
                            || "NotBlank".equals(errorCode)) {

                        fieldErrors.put(
                                field,
                                error.getDefaultMessage()
                        );
                    }
                });

        ErrorResponse response = buildErrorResponse(
                HttpStatus.BAD_REQUEST,
                "Validation failed",
                request
        );

        response.setFieldErrors(fieldErrors);

        return ResponseEntity
                .badRequest()
                .body(response);
    }

    @ExceptionHandler(DisabledException.class)
    public ResponseEntity<ErrorResponse> handleDisabledException(
            DisabledException exception,
            HttpServletRequest request
    ) {
        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body(
                        buildErrorResponse(
                                HttpStatus.FORBIDDEN,
                                exception.getMessage(),
                                request
                        )
                );
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDeniedException(
            AccessDeniedException exception,
            HttpServletRequest request
    ) {
        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body(
                        buildErrorResponse(
                                HttpStatus.FORBIDDEN,
                                exception.getMessage(),
                                request
                        )
                );
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorResponse> handleAuthenticationException(
            AuthenticationException exception,
            HttpServletRequest request
    ) {
        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(
                        buildErrorResponse(
                                HttpStatus.UNAUTHORIZED,
                                exception.getMessage(),
                                request
                        )
                );
    }

    private ResponseEntity<ErrorResponse> buildErrorResponseEntity(
            HttpStatus status,
            Exception exception,
            HttpServletRequest request
    ) {
        return ResponseEntity
                .status(status)
                .body(
                        buildErrorResponse(
                                status,
                                exception.getMessage(),
                                request
                        )
                );
    }

    private ErrorResponse buildErrorResponse(
            HttpStatus status,
            String message,
            HttpServletRequest request
    ) {
        return new ErrorResponse(
                status.value(),
                status.getReasonPhrase(),
                message,
                request.getRequestURI()
        );
    }
}