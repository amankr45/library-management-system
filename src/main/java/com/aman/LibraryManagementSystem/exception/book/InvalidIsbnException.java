package com.aman.LibraryManagementSystem.exception.book;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class InvalidIsbnException extends DomainException {

    public InvalidIsbnException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}
