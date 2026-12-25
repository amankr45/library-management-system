package com.aman.LibraryManagementSystem.exception.hold;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class HoldLimitExceededException extends DomainException {

    public HoldLimitExceededException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
