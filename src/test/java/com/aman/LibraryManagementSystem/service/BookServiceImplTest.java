package com.aman.LibraryManagementSystem.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.aman.LibraryManagementSystem.dto.request.BookBatchItemRequest;
import com.aman.LibraryManagementSystem.dto.request.BookRequest;
import com.aman.LibraryManagementSystem.dto.request.CreateBookCopiesRequest;
import com.aman.LibraryManagementSystem.dto.response.BookCopyResponse;
import com.aman.LibraryManagementSystem.dto.response.BookResponse;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.exception.ResourceInUseException;
import com.aman.LibraryManagementSystem.exception.book.DuplicateBarcodeException;
import com.aman.LibraryManagementSystem.exception.book.DuplicateBookException;
import com.aman.LibraryManagementSystem.exception.book.InvalidBatchImportException;
import com.aman.LibraryManagementSystem.mapper.BookMapper;
import com.aman.LibraryManagementSystem.repository.BookCopyRepository;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import com.aman.LibraryManagementSystem.service.impl.BookServiceImpl;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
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
    void shouldRejectJsonBatchWhenAggregateCopiesExceedCapBeforeAnyTransaction() {
        List<BookBatchItemRequest> items =
                List.of(
                        new BookBatchItemRequest(
                                "Book One", "Author One", "9780132350884", "PROGRAMMING", 1000),
                        new BookBatchItemRequest(
                                "Book Two", "Author Two", "9780134685991", "PROGRAMMING", 1000),
                        new BookBatchItemRequest(
                                "Book Three", "Author Three", "9780201633610", "PROGRAMMING", 1));

        InvalidBatchImportException ex =
                assertThrows(
                        InvalidBatchImportException.class,
                        () -> bookService.importBooksBatch(items));

        assertEquals(
                "Batch import exceeds maximum allowed total copies of "
                        + BookServiceImpl.MAX_TOTAL_COPIES_PER_BATCH,
                ex.getMessage());
        verifyNoInteractions(transactionManager, bookRepository, bookCopyRepository);
    }

    @Test
    void shouldRejectCsvImportWhenAggregateCopiesExceedCapBeforeAnyTransaction() {
        String csv =
                """
                title,author,isbn,category,copies
                Book One,Author One,9780132350884,PROGRAMMING,1000
                Book Two,Author Two,9780134685991,PROGRAMMING,1000
                Book Three,Author Three,9780201633610,PROGRAMMING,1000
                """;
        MockMultipartFile file =
                new MockMultipartFile(
                        "file", "batch.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        InvalidBatchImportException ex =
                assertThrows(
                        InvalidBatchImportException.class,
                        () -> bookService.importBooksFromCsv(file));

        assertEquals(
                "Batch import exceeds maximum allowed total copies of "
                        + BookServiceImpl.MAX_TOTAL_COPIES_PER_BATCH,
                ex.getMessage());
        verifyNoInteractions(transactionManager, bookRepository, bookCopyRepository);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldBatchCheckPrefixAndSaveAllWhenCreatingAutoGeneratedCopies() {
        Long bookId = 7L;
        Book existingBook =
                new Book(
                        "Clean Code",
                        "Robert C. Martin",
                        "9780132350884",
                        BookCategory.PROGRAMMING);

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(existingBook));
        when(bookCopyRepository.countByBookId(existingBook.getId())).thenReturn(1L);
        when(bookCopyRepository.findBarcodesByPrefix("9780132350884-"))
                .thenReturn(Set.of("9780132350884-001", "9780132350884-002"));
        when(bookCopyRepository.saveAll(anyList()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(bookCopyRepository.findByBookIdOrderByIdAsc(existingBook.getId()))
                .thenReturn(List.of());
        when(bookMapper.toCopyResponse(any(BookCopy.class)))
                .thenAnswer(
                        invocation -> {
                            BookCopy c = invocation.getArgument(0);
                            return new BookCopyResponse(
                                    null, bookId, c.getBarcode(), c.getStatus());
                        });

        List<BookCopyResponse> result =
                bookService.addBookCopies(bookId, new CreateBookCopiesRequest(3));

        assertEquals(3, result.size());
        assertEquals(
                List.of("9780132350884-003", "9780132350884-004", "9780132350884-005"),
                result.stream().map(BookCopyResponse::getBarcode).toList());

        ArgumentCaptor<List<BookCopy>> captor = ArgumentCaptor.forClass(List.class);
        verify(bookCopyRepository).saveAll(captor.capture());
        assertEquals(3, captor.getValue().size());
        assertTrue(captor.getValue().stream().allMatch(c -> c.getStatus() == BookStatus.AVAILABLE));
        verify(bookCopyRepository, never()).existsByBarcode(anyString());
        verify(bookCopyRepository, never()).save(any(BookCopy.class));
    }

    @Test
    void shouldRejectDuplicateCustomBarcodesInSingleBatchLookup() {
        Long bookId = 7L;
        Book existingBook =
                new Book(
                        "Clean Code",
                        "Robert C. Martin",
                        "9780132350884",
                        BookCategory.PROGRAMMING);

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(existingBook));
        when(bookCopyRepository.findExistingBarcodes(List.of("BC-1", "BC-2")))
                .thenReturn(Set.of("BC-2"));

        assertThrows(
                DuplicateBarcodeException.class,
                () ->
                        bookService.addBookCopies(
                                bookId, new CreateBookCopiesRequest(2, List.of("BC-1", "BC-2"))));

        verify(bookCopyRepository).findExistingBarcodes(List.of("BC-1", "BC-2"));
        verify(bookCopyRepository, never()).existsByBarcode(anyString());
        verify(bookCopyRepository, never()).saveAll(anyList());
    }

    @Test
    void shouldRejectDuplicateCustomBarcodesWithinSameRequest() {
        Long bookId = 7L;
        Book existingBook =
                new Book(
                        "Clean Code",
                        "Robert C. Martin",
                        "9780132350884",
                        BookCategory.PROGRAMMING);

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(existingBook));

        assertThrows(
                DuplicateBarcodeException.class,
                () ->
                        bookService.addBookCopies(
                                bookId, new CreateBookCopiesRequest(2, List.of("BC-1", "BC-1"))));

        verify(bookCopyRepository, never()).findExistingBarcodes(any());
        verify(bookCopyRepository, never()).saveAll(anyList());
    }
}
