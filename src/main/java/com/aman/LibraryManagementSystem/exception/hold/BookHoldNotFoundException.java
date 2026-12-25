package com.aman.LibraryManagementSystem.exception.hold;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class BookHoldNotFoundException extends DomainException {

    public BookHoldNotFoundException(Long holdId) {
        super(HttpStatus.NOT_FOUND, "Book hold not found with id : " + holdId);
    }
}
