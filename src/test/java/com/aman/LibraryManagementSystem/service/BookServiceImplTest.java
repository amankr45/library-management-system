package com.aman.LibraryManagementSystem.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.aman.LibraryManagementSystem.dto.request.BookBatchItemRequest;
import com.aman.LibraryManagementSystem.dto.request.BookRequest;
import com.aman.LibraryManagementSystem.dto.request.CreateBookCopiesRequest;
import com.aman.LibraryManagementSystem.dto.response.BookBatchImportResponse;
import com.aman.LibraryManagementSystem.dto.response.BookResponse;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.exception.ResourceInUseException;
import com.aman.LibraryManagementSystem.exception.book.DuplicateBookException;
import com.aman.LibraryManagementSystem.exception.book.InvalidBatchImportException;
import com.aman.LibraryManagementSystem.mapper.BookMapper;
import com.aman.LibraryManagementSystem.repository.BookCopyRepository;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import com.aman.LibraryManagementSystem.service.impl.BookServiceImpl;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;

@ExtendWith(MockitoExtension.class)
class BookServiceImplTest {

    @Mock private BookRepository bookRepository;

    @Mock private BookCopyRepository bookCopyRepository;

    @Mock private BookIssueRepository bookIssueRepository;

    @Mock private BookMapper bookMapper;

    @Mock private PlatformTransactionManager transactionManager;

    @InjectMocks private BookServiceImpl bookService;

    @Test
    void shouldRejectUpdateWhenNewIsbnAlreadyExists() {
        Long bookId = 1L;
        Book existingBook =
                new Book(
                        "Clean Code",
                        "Robert C. Martin",
                        "9780132350884",
                        BookCategory.PROGRAMMING);

        BookRequest request = new BookRequest();
        request.setTitle("Clean Code");
        request.setAuthor("Robert C. Martin");
        request.setIsbn("978-0-13-468599-1");
        request.setCategory(BookCategory.PROGRAMMING);

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(existingBook));
        when(bookRepository.existsByIsbn("9780134685991")).thenReturn(true);

        assertThrows(DuplicateBookException.class, () -> bookService.updateBook(bookId, request));

        verify(bookRepository).existsByIsbn("9780134685991");
        verify(bookRepository, never()).save(any());
        verifyNoInteractions(bookMapper);
    }

    @Test
    void shouldAllowUpdateWhenIsbnIsUnchangedAfterNormalization() {
        Long bookId = 1L;
        Book existingBook =
                new Book(
                        "Clean Code",
                        "Robert C. Martin",
                        "9780132350884",
                        BookCategory.PROGRAMMING);

        BookRequest request = new BookRequest();
        request.setTitle("Clean Code Updated");
        request.setAuthor("Robert C. Martin");
        request.setIsbn("978-0-13-235088-4");
        request.setCategory(BookCategory.PROGRAMMING);

        BookResponse expectedResponse = new BookResponse();
        expectedResponse.setId(bookId);
        expectedResponse.setTitle("Clean Code Updated");

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(existingBook));
        when(bookRepository.save(existingBook)).thenReturn(existingBook);
        when(bookCopyRepository.findByBookIdOrderByIdAsc(bookId)).thenReturn(List.of());
        when(bookMapper.toResponse(existingBook, List.of())).thenReturn(expectedResponse);

        BookResponse result = bookService.updateBook(bookId, request);

        assertSame(expectedResponse, result);
        verify(bookRepository, never()).existsByIsbn(any());
        verify(bookMapper).updateEntity(request, existingBook);
        verify(bookRepository).save(existingBook);
    }

    @Test
    void shouldBlockDeleteWhenBookHasIssueRecords() {
        Long bookId = 1L;
        Book existingBook =
                new Book(
                        "Clean Code",
                        "Robert C. Martin",
                        "9780132350884",
                        BookCategory.PROGRAMMING);

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(existingBook));
        when(bookIssueRepository.existsByBookId(bookId)).thenReturn(true);

        assertThrows(ResourceInUseException.class, () -> bookService.deleteBook(bookId));

        verify(bookIssueRepository).existsByBookId(bookId);
        verify(bookRepository, never()).delete(any(Book.class));
    }

    @Test
    void shouldDeleteBookWhenNoIssueRecordsExist() {
        Long bookId = 1L;
        Book existingBook =
                new Book(
                        "Clean Code",
                        "Robert C. Martin",
                        "9780132350884",
                        BookCategory.PROGRAMMING);

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(existingBook));
        when(bookIssueRepository.existsByBookId(bookId)).thenReturn(false);

        bookService.deleteBook(bookId);

        verify(bookIssueRepository).existsByBookId(bookId);
        verify(bookRepository).delete(existingBook);
    }

    @Test
    void shouldSanitizeDataIntegrityViolationExceptionInBatchImport() {
        BookBatchItemRequest item =
                new BookBatchItemRequest(
                        "Clean Code", "Robert C. Martin", "9780132350884", "PROGRAMMING", 1);

        when(bookRepository.findByIsbn("9780132350884")).thenReturn(Optional.empty());
        when(bookRepository.save(any(Book.class)))
                .thenThrow(
                        new DataIntegrityViolationException(
                                "could not execute statement [ERROR: duplicate key value violates"
                                        + " unique constraint \"uk_books_isbn\"] [insert into"
                                        + " books (author,category,isbn,status,title,id) values"
                                        + " (?,?,?,?,?,?)]"));

        BookBatchImportResponse response = bookService.importBooksBatch(List.of(item));

        assertEquals(1, response.getTotalRows());
        assertEquals(0, response.getSucceededRows());
        assertEquals(1, response.getFailedRows());
        assertEquals(1, response.getErrors().size());

        String errorMessage = response.getErrors().getFirst().getMessage();
        assertEquals("Row conflicts with existing data or database constraints.", errorMessage);
        assertFalse(errorMessage.contains("could not execute statement"));
        assertFalse(errorMessage.contains("insert into"));
        assertFalse(errorMessage.contains("uk_books_isbn"));
    }

    @Test
    void shouldPreserveDuplicateBarcodeDomainMessageInBatchImport() {
        BookBatchItemRequest item =
                new BookBatchItemRequest(
                        "Clean Code", "Robert C. Martin", "9780132350884", "PROGRAMMING", 1);
        item.setBarcode("BC-EXISTING-001");

        Book existingBook =
                new Book(
                        "Clean Code",
                        "Robert C. Martin",
                        "9780132350884",
                        BookCategory.PROGRAMMING);
        when(bookRepository.findByIsbn("9780132350884")).thenReturn(Optional.of(existingBook));
        when(bookCopyRepository.countByBookId(existingBook.getId())).thenReturn(1L);
        when(bookCopyRepository.existsByBarcode("BC-EXISTING-001")).thenReturn(true);

        BookBatchImportResponse response = bookService.importBooksBatch(List.of(item));

        assertEquals(1, response.getFailedRows());
        assertEquals(1, response.getErrors().size());
        assertTrue(response.getErrors().getFirst().getMessage().contains("BC-EXISTING-001"));
    }

    @Test
    void shouldRejectOverlongBarcodeBeforePersistenceInBatchImport() {
        BookBatchItemRequest item =
                new BookBatchItemRequest(
                        "Clean Code", "Robert C. Martin", "9780132350884", "PROGRAMMING", 1);
        item.setBarcode("BC-" + "A".repeat(62));

        BookBatchImportResponse response = bookService.importBooksBatch(List.of(item));

        assertEquals(1, response.getTotalRows());
        assertEquals(0, response.getSucceededRows());
        assertEquals(1, response.getFailedRows());
        assertEquals(1, response.getErrors().size());
        assertEquals(
                "Barcode must not exceed 64 characters",
                response.getErrors().getFirst().getMessage());
        verifyNoInteractions(bookRepository, bookCopyRepository);
    }

    @Test
    void shouldAcceptMaxLength64BarcodeInBatchImport() {
        String maxLengthBarcode = "B".repeat(64);
        BookBatchItemRequest item =
                new BookBatchItemRequest(
                        "Clean Code", "Robert C. Martin", "9780132350884", "PROGRAMMING", 1);
        item.setBarcode(maxLengthBarcode);

        Book savedBook =
                new Book(
                        "Clean Code",
                        "Robert C. Martin",
                        "9780132350884",
                        BookCategory.PROGRAMMING);
        when(bookRepository.findByIsbn("9780132350884")).thenReturn(Optional.empty());
        when(bookRepository.save(any(Book.class))).thenReturn(savedBook);
        when(bookCopyRepository.countByBookId(savedBook.getId())).thenReturn(0L);
        when(bookCopyRepository.existsByBarcode(maxLengthBarcode)).thenReturn(false);
        when(bookCopyRepository.save(any(BookCopy.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        BookBatchImportResponse response = bookService.importBooksBatch(List.of(item));

        assertEquals(1, response.getSucceededRows());
        assertEquals(0, response.getFailedRows());
        assertTrue(response.getErrors().isEmpty());
    }

    @Test
    void shouldRejectOverlongBarcodeInAddBookCopies() {
        Long bookId = 1L;
        Book existingBook =
                new Book(
                        "Clean Code",
                        "Robert C. Martin",
                        "9780132350884",
                        BookCategory.PROGRAMMING);
        CreateBookCopiesRequest request =
                new CreateBookCopiesRequest(1, List.of("BC-" + "A".repeat(70)));

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(existingBook));
        when(bookCopyRepository.countByBookId(existingBook.getId())).thenReturn(0L);

        InvalidBatchImportException ex =
                assertThrows(
                        InvalidBatchImportException.class,
                        () -> bookService.addBookCopies(bookId, request));

        assertEquals("Barcode must not exceed 64 characters", ex.getMessage());
        verify(bookCopyRepository, never()).save(any(BookCopy.class));
    }
}
