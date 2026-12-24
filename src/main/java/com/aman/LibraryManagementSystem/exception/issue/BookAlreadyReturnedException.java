package com.aman.LibraryManagementSystem.exception.issue;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class BookAlreadyReturnedException extends DomainException {

    public BookAlreadyReturnedException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
