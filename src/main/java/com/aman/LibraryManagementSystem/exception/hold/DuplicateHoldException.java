package com.aman.LibraryManagementSystem.exception.hold;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class DuplicateHoldException extends DomainException {

    public DuplicateHoldException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
