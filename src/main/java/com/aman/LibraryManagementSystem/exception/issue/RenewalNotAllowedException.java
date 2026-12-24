package com.aman.LibraryManagementSystem.exception.issue;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class RenewalNotAllowedException extends DomainException {

    public RenewalNotAllowedException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
