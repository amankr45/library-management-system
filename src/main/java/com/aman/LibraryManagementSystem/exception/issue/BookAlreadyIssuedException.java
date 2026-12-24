package com.aman.LibraryManagementSystem.exception.issue;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class BookAlreadyIssuedException extends DomainException {

    public BookAlreadyIssuedException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
