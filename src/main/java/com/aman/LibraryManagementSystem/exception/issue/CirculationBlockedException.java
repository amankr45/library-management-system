package com.aman.LibraryManagementSystem.exception.issue;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class CirculationBlockedException extends DomainException {

    public CirculationBlockedException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
