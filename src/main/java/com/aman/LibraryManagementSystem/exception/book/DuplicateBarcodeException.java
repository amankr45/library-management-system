package com.aman.LibraryManagementSystem.exception.book;

import com.aman.LibraryManagementSystem.exception.DomainException;
import org.springframework.http.HttpStatus;

public class DuplicateBarcodeException extends DomainException {

    public DuplicateBarcodeException(String barcode) {
        super(HttpStatus.CONFLICT, "Book copy barcode already exists : " + barcode);
    }
}
