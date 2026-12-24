package com.aman.LibraryManagementSystem.dto.request;

import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.validation.ValidIsbn;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class BookRequest {

    public static final String AUTHOR_PATTERN = "^[\\p{L}\\p{M} .',-]+$";

    @NotBlank(message = "Title is required")
    @Size(
            min = 2,
            max = 200,
            message = "Title must be between 2 and 200 characters"
    )
    private String title;

    @NotBlank(message = "Author is required")
    @Size(
            min = 2,
            max = 100,
            message = "Author name must be between 2 and 100 characters"
    )
    @Pattern(
            regexp = AUTHOR_PATTERN,
            message = "Author name contains invalid characters"
    )
    private String author;

    @NotBlank(message = "ISBN is required")
    @ValidIsbn
    private String isbn;

    @NotNull(message = "Category is required.")
    private BookCategory category;

    @Min(value = 1, message = "Copies must be at least 1")
    @Max(value = 1000, message = "Copies must not exceed 1000")
    private Integer copies;

    public BookRequest() {
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(
            String title
    ) {
        this.title = title;
    }

    public String getAuthor() {
        return author;
    }

    public void setAuthor(
            String author
    ) {
        this.author = author;
    }

    public String getIsbn() {
        return isbn;
    }

    public void setIsbn(
            String isbn
    ) {
        this.isbn = isbn;
    }

    public BookCategory getCategory() {
        return category;
    }

    public void setCategory(
            BookCategory category
    ) {
        this.category = category;
    }

    public Integer getCopies() {
        return copies;
    }

    public void setCopies(Integer copies) {
        this.copies = copies;
    }
}