package com.aman.LibraryManagementSystem.service;

import com.aman.LibraryManagementSystem.dto.request.BookBatchItemRequest;
import com.aman.LibraryManagementSystem.dto.request.BookRequest;
import com.aman.LibraryManagementSystem.dto.request.CreateBookCopiesRequest;
import com.aman.LibraryManagementSystem.dto.request.UpdateBookCopyStatusRequest;
import com.aman.LibraryManagementSystem.dto.response.BookBatchImportResponse;
import com.aman.LibraryManagementSystem.dto.response.BookCopyResponse;
import com.aman.LibraryManagementSystem.dto.response.BookPageResponse;
import com.aman.LibraryManagementSystem.dto.response.BookResponse;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import java.io.IOException;
import java.io.OutputStream;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

public interface BookService {

    BookResponse createBook(BookRequest request);

    BookResponse getBookById(Long id);

    BookPageResponse getAllBooks(
            String search, BookCategory category, BookStatus status, Pageable pageable);

    void exportBooksToCsv(
            String search, BookCategory category, BookStatus status, OutputStream outputStream)
            throws IOException;

    BookResponse updateBook(Long id, BookRequest request);

    void deleteBook(Long id);

    List<BookCopyResponse> getBookCopies(Long bookId);

    List<BookCopyResponse> addBookCopies(Long bookId, CreateBookCopiesRequest request);

    BookCopyResponse updateBookCopyStatus(
            Long bookId, Long copyId, UpdateBookCopyStatusRequest request);

    BookBatchImportResponse importBooksFromCsv(MultipartFile file);

    BookBatchImportResponse importBooksBatch(List<BookBatchItemRequest> items);
}
