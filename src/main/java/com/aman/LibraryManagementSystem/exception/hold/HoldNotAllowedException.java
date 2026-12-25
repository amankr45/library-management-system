package com.aman.LibraryManagementSystem.exception.hold;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class HoldNotAllowedException extends DomainException {

    public HoldNotAllowedException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
