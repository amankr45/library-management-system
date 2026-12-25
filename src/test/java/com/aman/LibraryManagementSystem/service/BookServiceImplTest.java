package com.aman.LibraryManagementSystem.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.aman.LibraryManagementSystem.dto.request.BookRequest;
import com.aman.LibraryManagementSystem.dto.request.CreateBookCopiesRequest;
import com.aman.LibraryManagementSystem.dto.request.UpdateBookCopyStatusRequest;
import com.aman.LibraryManagementSystem.dto.response.BookCopyResponse;
import com.aman.LibraryManagementSystem.dto.response.BookPageResponse;
import com.aman.LibraryManagementSystem.dto.response.BookResponse;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.exception.ResourceInUseException;
import com.aman.LibraryManagementSystem.exception.book.DuplicateBookException;
import com.aman.LibraryManagementSystem.mapper.BookMapper;
import com.aman.LibraryManagementSystem.repository.BookCopyRepository;
import com.aman.LibraryManagementSystem.repository.BookCopyStatusCount;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import com.aman.LibraryManagementSystem.service.impl.BookServiceImpl;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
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
        when(bookCopyRepository.countStatusByBookId(bookId)).thenReturn(List.of());
        when(bookMapper.toResponse(existingBook, Map.of())).thenReturn(expectedResponse);

        BookResponse result = bookService.updateBook(bookId, request);

        assertSame(expectedResponse, result);
        verify(bookRepository, never()).existsByIsbn(any());
        verify(bookMapper).updateEntity(request, existingBook);
        verify(bookRepository).save(existingBook);
        verify(bookCopyRepository).countStatusByBookId(bookId);
        verify(bookCopyRepository, never()).findByBookIdOrderByIdAsc(any());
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
    void shouldUseGroupedStatusCountsForGetAllBooksWithoutFullCopyFetch() {
        Book book1 = mock(Book.class);
        Book book2 = mock(Book.class);
        when(book1.getId()).thenReturn(10L);
        when(book2.getId()).thenReturn(20L);

        Pageable pageable = PageRequest.of(0, 12);
        when(bookRepository.findAll(any(Specification.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(book1, book2), pageable, 2));

        when(bookCopyRepository.countStatusByBookIdIn(List.of(10L, 20L)))
                .thenReturn(
                        List.of(
                                new BookCopyStatusCount(10L, BookStatus.AVAILABLE, 3L),
                                new BookCopyStatusCount(10L, BookStatus.ISSUED, 2L),
                                new BookCopyStatusCount(20L, BookStatus.DAMAGED, 4L)));

        BookResponse r1 = new BookResponse();
        r1.setId(10L);
        BookResponse r2 = new BookResponse();
        r2.setId(20L);

        when(bookMapper.toResponse(
                        eq(book1), eq(Map.of(BookStatus.AVAILABLE, 3L, BookStatus.ISSUED, 2L))))
                .thenReturn(r1);
        when(bookMapper.toResponse(eq(book2), eq(Map.of(BookStatus.DAMAGED, 4L)))).thenReturn(r2);

        BookPageResponse page = bookService.getAllBooks(null, null, null, pageable);

        assertEquals(2, page.getContent().size());
        verify(bookCopyRepository).countStatusByBookIdIn(List.of(10L, 20L));
        verify(bookCopyRepository, never()).findByBookIdIn(any());
        verify(bookCopyRepository, never()).findByBookIdOrderByIdAsc(any());
    }

    @Test
    void shouldUseGroupedStatusCountsForGetBookByIdWithoutFullCopyFetch() {
        Long bookId = 5L;
        Book book =
                new Book(
                        "Clean Code",
                        "Robert C. Martin",
                        "9780132350884",
                        BookCategory.PROGRAMMING);
        BookResponse expected = new BookResponse();
        expected.setId(bookId);

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(book));
        when(bookCopyRepository.countStatusByBookId(bookId))
                .thenReturn(List.of(new BookCopyStatusCount(bookId, BookStatus.RESERVED, 2L)));
        when(bookMapper.toResponse(book, Map.of(BookStatus.RESERVED, 2L))).thenReturn(expected);

        BookResponse result = bookService.getBookById(bookId);

        assertSame(expected, result);
        verify(bookCopyRepository).countStatusByBookId(bookId);
        verify(bookCopyRepository, never()).findByBookIdOrderByIdAsc(any());
    }

    @Test
    void shouldFlushAndUseGroupedStatusCountsInAddBookCopiesAndUpdateBookCopyStatus() {
        Long bookId = 7L;
        Book book = mock(Book.class);
        when(book.getId()).thenReturn(bookId);
        when(book.getIsbn()).thenReturn("9780132350884");
        when(book.getStatus()).thenReturn(BookStatus.DAMAGED);

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(book));
        when(bookCopyRepository.countByBookId(bookId)).thenReturn(1L);
        when(bookCopyRepository.existsByBarcode(any())).thenReturn(false);
        when(bookCopyRepository.save(any(BookCopy.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(bookCopyRepository.countStatusByBookId(bookId))
                .thenReturn(
                        List.of(
                                new BookCopyStatusCount(bookId, BookStatus.DAMAGED, 1L),
                                new BookCopyStatusCount(bookId, BookStatus.AVAILABLE, 1L)));
        when(bookMapper.toCopyResponse(any(BookCopy.class)))
                .thenReturn(
                        new BookCopyResponse(
                                1L, bookId, "9780132350884-002", BookStatus.AVAILABLE));

        CreateBookCopiesRequest addRequest = new CreateBookCopiesRequest();
        addRequest.setCount(1);
        bookService.addBookCopies(bookId, addRequest);

        verify(bookCopyRepository).flush();
        verify(bookCopyRepository).countStatusByBookId(bookId);
        verify(book).setStatus(BookStatus.AVAILABLE);
        verify(bookCopyRepository, never()).findByBookIdOrderByIdAsc(any());

        BookCopy existingCopy = new BookCopy(book, "BC-1", BookStatus.AVAILABLE);
        when(bookCopyRepository.findByIdAndBookId(99L, bookId))
                .thenReturn(Optional.of(existingCopy));
        when(bookCopyRepository.countStatusByBookId(bookId))
                .thenReturn(List.of(new BookCopyStatusCount(bookId, BookStatus.LOST, 1L)));

        UpdateBookCopyStatusRequest statusRequest = new UpdateBookCopyStatusRequest();
        statusRequest.setStatus(BookStatus.LOST);
        bookService.updateBookCopyStatus(bookId, 99L, statusRequest);

        verify(bookCopyRepository, times(2)).flush();
        verify(bookCopyRepository, times(2)).countStatusByBookId(bookId);
        verify(book).setStatus(BookStatus.LOST);
        verify(bookCopyRepository, never()).findByBookIdOrderByIdAsc(any());
    }
}
