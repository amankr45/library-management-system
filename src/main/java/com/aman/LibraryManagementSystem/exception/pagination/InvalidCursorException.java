package com.aman.LibraryManagementSystem.exception.pagination;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class InvalidCursorException extends DomainException {

    public InvalidCursorException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}
