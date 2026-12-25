package com.aman.LibraryManagementSystem.exception.book;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class InvalidBatchImportException extends DomainException {

    public InvalidBatchImportException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}
