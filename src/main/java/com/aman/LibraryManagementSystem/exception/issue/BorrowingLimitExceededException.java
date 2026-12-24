package com.aman.LibraryManagementSystem.exception.issue;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class BorrowingLimitExceededException extends DomainException {

    public BorrowingLimitExceededException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
