package com.aman.LibraryManagementSystem.exception.book;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class DuplicateBookException
        extends DomainException {

    public DuplicateBookException(
            String message
    ) {
        super(HttpStatus.CONFLICT, message);
    }

}