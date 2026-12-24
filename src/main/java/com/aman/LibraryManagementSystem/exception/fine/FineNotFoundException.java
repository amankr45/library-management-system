package com.aman.LibraryManagementSystem.exception.fine;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class FineNotFoundException extends DomainException {

    public FineNotFoundException(Long id) {
        super(HttpStatus.NOT_FOUND, "Fine not found with id : " + id);
    }
}
