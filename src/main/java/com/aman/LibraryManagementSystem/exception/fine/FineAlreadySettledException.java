package com.aman.LibraryManagementSystem.exception.fine;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class FineAlreadySettledException extends DomainException {

    public FineAlreadySettledException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
