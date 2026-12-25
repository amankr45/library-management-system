package com.aman.LibraryManagementSystem.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.aman.LibraryManagementSystem.dto.request.BookBatchItemRequest;
import com.aman.LibraryManagementSystem.dto.request.BookRequest;
import com.aman.LibraryManagementSystem.dto.response.BookBatchImportResponse;
import com.aman.LibraryManagementSystem.dto.response.BookResponse;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.exception.ResourceInUseException;
import com.aman.LibraryManagementSystem.exception.book.DuplicateBookException;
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
import org.springframework.transaction.support.SimpleTransactionStatus;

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
    void shouldFallbackToRowByRowReplayWhenChunkFlushThrowsDataIntegrityViolation() {
        BookBatchItemRequest first = new BookBatchItemRequest();
        first.setTitle("Clean Code");
        first.setAuthor("Robert C. Martin");
        first.setIsbn("9780132350884");
        first.setCategory("PROGRAMMING");
        first.setCopies(1);

        BookBatchItemRequest second = new BookBatchItemRequest();
        second.setTitle("Effective Java");
        second.setAuthor("Joshua Bloch");
        second.setIsbn("9780134685991");
        second.setCategory("PROGRAMMING");
        second.setCopies(1);
        second.setBarcode("CONCURRENT-BC-1");

        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(bookRepository.findByIsbnIn(anyCollection())).thenReturn(List.of());
        when(bookCopyRepository.findBarcodesByBarcodeIn(anyCollection()))
                .thenReturn(List.of())
                .thenReturn(List.of())
                .thenReturn(List.of("CONCURRENT-BC-1"));
        doThrow(new DataIntegrityViolationException("Concurrent unique constraint violation"))
                .when(bookCopyRepository)
                .flush();

        when(bookRepository.findByIsbn("9780132350884")).thenReturn(Optional.empty());
        when(bookRepository.findByIsbn("9780134685991")).thenReturn(Optional.empty());
        when(bookRepository.save(any(Book.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookCopyRepository.saveAll(anyIterable())).thenAnswer(inv -> inv.getArgument(0));

        BookBatchImportResponse response = bookService.importBooksBatch(List.of(first, second));

        assertEquals(2, response.getTotalRows());
        assertEquals(1, response.getSucceededRows());
        assertEquals(1, response.getFailedRows());
        assertEquals(1, response.getTitlesCreated());
        assertEquals(0, response.getExistingTitlesMatched());
        assertEquals(1, response.getCopiesCreated());
        assertEquals(1, response.getErrors().size());
        assertEquals(2, response.getErrors().getFirst().getLineNumber());
        assertEquals(
                "Book copy barcode already exists : CONCURRENT-BC-1",
                response.getErrors().getFirst().getMessage());
    }
}
