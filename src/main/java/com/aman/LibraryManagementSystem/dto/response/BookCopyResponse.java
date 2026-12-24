package com.aman.LibraryManagementSystem.dto.response;

import com.aman.LibraryManagementSystem.enums.BookStatus;

public class BookCopyResponse {

    private Long id;
    private Long bookId;
    private String barcode;
    private BookStatus status;

    public BookCopyResponse() {
    }

    public BookCopyResponse(Long id, Long bookId, String barcode, BookStatus status) {
        this.id = id;
        this.bookId = bookId;
        this.barcode = barcode;
        this.status = status;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getBookId() {
        return bookId;
    }

    public void setBookId(Long bookId) {
        this.bookId = bookId;
    }

    public String getBarcode() {
        return barcode;
    }

    public void setBarcode(String barcode) {
        this.barcode = barcode;
    }

    public BookStatus getStatus() {
        return status;
    }

    public void setStatus(BookStatus status) {
        this.status = status;
    }
}
