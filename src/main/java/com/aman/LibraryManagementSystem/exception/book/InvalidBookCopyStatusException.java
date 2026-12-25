package com.aman.LibraryManagementSystem.exception.book;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class InvalidBookCopyStatusException extends DomainException {

    public InvalidBookCopyStatusException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}
