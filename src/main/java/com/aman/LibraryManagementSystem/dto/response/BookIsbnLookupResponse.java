package com.aman.LibraryManagementSystem.dto.response;

import com.aman.LibraryManagementSystem.enums.BookCategory;

public class BookIsbnLookupResponse {

    private String normalizedIsbn;
    private String title;
    private String author;
    private BookCategory suggestedCategory;
    private String publisher;
    private Integer publishYear;
    private boolean alreadyInCatalog;
    private Long existingBookId;
    private String source;

    public BookIsbnLookupResponse() {}

    public BookIsbnLookupResponse(
            String normalizedIsbn,
            String title,
            String author,
            BookCategory suggestedCategory,
            String publisher,
            Integer publishYear,
            boolean alreadyInCatalog,
            Long existingBookId,
            String source) {
        this.normalizedIsbn = normalizedIsbn;
        this.title = title;
        this.author = author;
        this.suggestedCategory = suggestedCategory;
        this.publisher = publisher;
        this.publishYear = publishYear;
        this.alreadyInCatalog = alreadyInCatalog;
        this.existingBookId = existingBookId;
        this.source = source;
    }

    public String getNormalizedIsbn() {
        return normalizedIsbn;
    }

    public void setNormalizedIsbn(String normalizedIsbn) {
        this.normalizedIsbn = normalizedIsbn;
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

    public BookCategory getSuggestedCategory() {
        return suggestedCategory;
    }

    public void setSuggestedCategory(BookCategory suggestedCategory) {
        this.suggestedCategory = suggestedCategory;
    }

    public String getPublisher() {
        return publisher;
    }

    public void setPublisher(String publisher) {
        this.publisher = publisher;
    }

    public Integer getPublishYear() {
        return publishYear;
    }

    public void setPublishYear(Integer publishYear) {
        this.publishYear = publishYear;
    }

    public boolean isAlreadyInCatalog() {
        return alreadyInCatalog;
    }

    public void setAlreadyInCatalog(boolean alreadyInCatalog) {
        this.alreadyInCatalog = alreadyInCatalog;
    }

    public Long getExistingBookId() {
        return existingBookId;
    }

    public void setExistingBookId(Long existingBookId) {
        this.existingBookId = existingBookId;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }
}
