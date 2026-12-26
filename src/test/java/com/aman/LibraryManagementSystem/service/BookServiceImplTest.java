package com.aman.LibraryManagementSystem.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.aman.LibraryManagementSystem.dto.request.BookRequest;
import com.aman.LibraryManagementSystem.dto.response.BookResponse;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.exception.ResourceInUseException;
import com.aman.LibraryManagementSystem.exception.book.DuplicateBookException;
import com.aman.LibraryManagementSystem.mapper.BookMapper;
import com.aman.LibraryManagementSystem.repository.BookCopyRepository;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import com.aman.LibraryManagementSystem.service.impl.BookServiceImpl;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;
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
    @SuppressWarnings("unchecked")
    void shouldExportBooksAcrossMultiplePagesAndHandleZeroCopyFallback() throws IOException {
        Book book1 =
                new Book(
                        "Clean Code",
                        "Robert C. Martin",
                        "9780132350884",
                        BookCategory.PROGRAMMING);
        ReflectionTestUtils.setField(book1, "id", 1L);

        Book book2 =
                new Book("Orphan Book", "No Copy Author", "9780134685991", BookCategory.SCIENCE);
        ReflectionTestUtils.setField(book2, "id", 2L);
        book2.setStatus(BookStatus.LOST);

        BookCopy copyB = new BookCopy(book1, "9780132350884-002", BookStatus.ISSUED);
        ReflectionTestUtils.setField(copyB, "id", 20L);
        BookCopy copyA = new BookCopy(book1, "9780132350884-001", BookStatus.AVAILABLE);
        ReflectionTestUtils.setField(copyA, "id", 10L);

        Pageable page0Req =
                PageRequest.of(
                        0, BookServiceImpl.EXPORT_PAGE_SIZE, Sort.by(Sort.Direction.ASC, "id"));
        Pageable page1Req =
                PageRequest.of(
                        1, BookServiceImpl.EXPORT_PAGE_SIZE, Sort.by(Sort.Direction.ASC, "id"));

        when(bookRepository.findAll(any(Specification.class), eq(page0Req)))
                .thenReturn(new PageImpl<>(List.of(book1), page0Req, 201));
        when(bookRepository.findAll(any(Specification.class), eq(page1Req)))
                .thenReturn(new PageImpl<>(List.of(book2), page1Req, 201));
        when(bookCopyRepository.findByBookIdIn(List.of(1L))).thenReturn(List.of(copyB, copyA));
        when(bookCopyRepository.findByBookIdIn(List.of(2L))).thenReturn(List.of());

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bookService.exportBooksToCsv(null, null, null, out);

        String csv = out.toString(StandardCharsets.UTF_8);
        assertEquals(
                "title,author,isbn,category,copies,barcode,status\r\n"
                        + "Clean Code,Robert C. Martin,9780132350884,PROGRAMMING,1,9780132350884-001,AVAILABLE\r\n"
                        + "Clean Code,Robert C. Martin,9780132350884,PROGRAMMING,1,9780132350884-002,ISSUED\r\n"
                        + "Orphan Book,No Copy Author,9780134685991,SCIENCE,0,,LOST\r\n",
                csv);
    }

    @Test
    void shouldPropagateIoExceptionWhenExportStreamFails() {
        OutputStream failingStream =
                new OutputStream() {
                    @Override
                    public void write(int b) throws IOException {
                        throw new IOException("Client disconnected");
                    }

                    @Override
                    public void write(byte[] b, int off, int len) throws IOException {
                        throw new IOException("Client disconnected");
                    }
                };

        Pageable page0Req =
                PageRequest.of(
                        0, BookServiceImpl.EXPORT_PAGE_SIZE, Sort.by(Sort.Direction.ASC, "id"));
        when(bookRepository.searchBooks("clean", null, null, page0Req))
                .thenReturn(new PageImpl<>(List.of(), page0Req, 0));

        assertThrows(
                IOException.class,
                () -> bookService.exportBooksToCsv("clean", null, null, failingStream));
    }
}
