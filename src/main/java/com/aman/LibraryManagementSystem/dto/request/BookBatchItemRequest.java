package com.aman.LibraryManagementSystem.dto.request;

public class BookBatchItemRequest {

    private String title;
    private String author;
    private String isbn;
    private String category;
    private Integer copies;
    private String barcode;

    public BookBatchItemRequest() {
    }

    public BookBatchItemRequest(
            String title,
            String author,
            String isbn,
            String category,
            Integer copies
    ) {
        this.title = title;
        this.author = author;
        this.isbn = isbn;
        this.category = category;
        this.copies = copies;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getAuthor() {
        return author;
    }

    public void setAuthor(String author) {
        this.author = author;
    }

    public String getIsbn() {
        return isbn;
    }

    public void setIsbn(String isbn) {
        this.isbn = isbn;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public Integer getCopies() {
        return copies;
    }

    public void setCopies(Integer copies) {
        this.copies = copies;
    }

    public String getBarcode() {
        return barcode;
    }

    public void setBarcode(String barcode) {
        this.barcode = barcode;
    }
}
