package com.aman.LibraryManagementSystem.mapper;

import com.aman.LibraryManagementSystem.dto.request.BookRequest;
import com.aman.LibraryManagementSystem.dto.response.BookCopyResponse;
import com.aman.LibraryManagementSystem.dto.response.BookResponse;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.util.InputSanitizer;
import java.util.Collection;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class BookMapper {

    public Book toEntity(BookRequest request) {

        return new Book(
                InputSanitizer.sanitize(request.getTitle()),
                InputSanitizer.sanitize(request.getAuthor()),
                InputSanitizer.normalizeIsbn(request.getIsbn()),
                request.getCategory());
    }

    public BookResponse toResponse(Book book) {
        return toResponse(book, book.getCopies());
    }

    public BookResponse toResponse(Book book, Collection<BookCopy> copies) {

        BookResponse response = new BookResponse();

        response.setId(book.getId());
        response.setTitle(book.getTitle());
        response.setAuthor(book.getAuthor());
        response.setIsbn(book.getIsbn());
        response.setCategory(book.getCategory());

        long totalCopies = copies == null ? 0 : copies.size();
        long availableCopies =
                copies == null
                        ? 0
                        : copies.stream()
                                .filter(copy -> copy.getStatus() == BookStatus.AVAILABLE)
                                .count();

        response.setTotalCopies(totalCopies);
        response.setAvailableCopies(availableCopies);
        response.setStatus(Book.deriveStatus(copies, book.getStatus()));

        return response;
    }

    public BookResponse toResponse(Book book, Map<BookStatus, Long> statusCounts) {

        BookResponse response = new BookResponse();

        response.setId(book.getId());
        response.setTitle(book.getTitle());
        response.setAuthor(book.getAuthor());
        response.setIsbn(book.getIsbn());
        response.setCategory(book.getCategory());

        long totalCopies = 0;
        long availableCopies = 0;
        if (statusCounts != null) {
            for (Map.Entry<BookStatus, Long> entry : statusCounts.entrySet()) {
                long count = entry.getValue() != null ? entry.getValue() : 0;
                if (count > 0) {
                    totalCopies += count;
                    if (entry.getKey() == BookStatus.AVAILABLE) {
                        availableCopies += count;
                    }
                }
            }
        }

        response.setTotalCopies(totalCopies);
        response.setAvailableCopies(availableCopies);
        response.setStatus(Book.deriveStatus(statusCounts, book.getStatus()));

        return response;
    }

    public BookCopyResponse toCopyResponse(BookCopy copy) {
        return new BookCopyResponse(
                copy.getId(), copy.getBook().getId(), copy.getBarcode(), copy.getStatus());
    }

    public void updateEntity(BookRequest request, Book book) {

        book.setTitle(InputSanitizer.sanitize(request.getTitle()));

        book.setAuthor(InputSanitizer.sanitize(request.getAuthor()));

        book.setIsbn(InputSanitizer.normalizeIsbn(request.getIsbn()));

        book.setCategory(request.getCategory());
    }
}
