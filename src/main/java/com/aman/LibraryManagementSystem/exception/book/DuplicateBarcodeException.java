package com.aman.LibraryManagementSystem.exception.book;

public class DuplicateBarcodeException extends RuntimeException {

    public DuplicateBarcodeException(String barcode) {
        super("Book copy barcode already exists : " + barcode);
    }
}
