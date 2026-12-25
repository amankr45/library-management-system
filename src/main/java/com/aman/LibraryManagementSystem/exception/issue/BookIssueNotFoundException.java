package com.aman.LibraryManagementSystem.exception.issue;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class BookIssueNotFoundException extends DomainException {

    public BookIssueNotFoundException(Long id) {
        super(HttpStatus.NOT_FOUND, "Book issue not found with id : " + id);
    }

    public BookIssueNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, message);
    }
}
