package com.aman.LibraryManagementSystem.exception.fine;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class InvalidFinePaymentException extends DomainException {

    public InvalidFinePaymentException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}
