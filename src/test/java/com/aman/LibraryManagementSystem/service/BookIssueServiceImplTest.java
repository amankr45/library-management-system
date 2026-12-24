package com.aman.LibraryManagementSystem.service;

import com.aman.LibraryManagementSystem.config.FineProperties;
import com.aman.LibraryManagementSystem.dto.request.BookIssueRequest;
import com.aman.LibraryManagementSystem.dto.response.BookIssuePageResponse;
import com.aman.LibraryManagementSystem.dto.response.BookIssueResponse;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookIssue;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.enums.IssueStatus;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.exception.book.BookNotFoundException;
import com.aman.LibraryManagementSystem.exception.issue.BookAlreadyIssuedException;
import com.aman.LibraryManagementSystem.exception.issue.BookAlreadyReturnedException;
import com.aman.LibraryManagementSystem.exception.issue.BookIssueNotFoundException;
import com.aman.LibraryManagementSystem.exception.member.MemberNotFoundException;
import com.aman.LibraryManagementSystem.mapper.BookIssueMapper;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import com.aman.LibraryManagementSystem.repository.MemberRepository;
import com.aman.LibraryManagementSystem.service.impl.BookIssueServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookIssueServiceImplTest {

    @Mock
    private BookIssueRepository bookIssueRepository;

    @Mock
    private BookRepository bookRepository;

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private BookIssueMapper bookIssueMapper;

    @Spy
    private Clock clock = Clock.systemDefaultZone();

    @Spy
    private FineProperties fineProperties = new FineProperties();

    @InjectMocks
    private BookIssueServiceImpl bookIssueService;

    // ============================================================
    // ISSUE BOOK TESTS
    // ============================================================

    @Test
    void shouldIssueBookSuccessfully() {

        // Arrange
        Long bookId = 101L;
        Long memberId = 1L;

        BookIssueRequest request = new BookIssueRequest(
                bookId,
                memberId
        );

        Book book = mock(Book.class);
        Member member = mock(Member.class);
        BookIssue bookIssue = mock(BookIssue.class);
        BookIssueResponse response = mock(BookIssueResponse.class);

        when(bookRepository.findById(bookId))
                .thenReturn(Optional.of(book));

        when(memberRepository.findById(memberId))
                .thenReturn(Optional.of(member));

        when(book.getStatus())
                .thenReturn(BookStatus.AVAILABLE);

        when(
                bookIssueMapper.toEntity(
                        eq(request),
                        eq(book),
                        eq(member),
                        any(LocalDate.class),
                        any(LocalDate.class),
                        eq(IssueStatus.ISSUED)
                )
        ).thenReturn(bookIssue);

        when(bookIssueRepository.save(bookIssue))
                .thenReturn(bookIssue);

        when(bookIssueMapper.toResponse(bookIssue))
                .thenReturn(response);

        // Act
        BookIssueResponse result =
                bookIssueService.issueBook(request);

        // Assert
        assertSame(response, result);

        verify(bookRepository)
                .findById(bookId);

        verify(memberRepository)
                .findById(memberId);

        verify(book)
                .setStatus(BookStatus.ISSUED);

        verify(bookIssueMapper)
                .toEntity(
                        eq(request),
                        eq(book),
                        eq(member),
                        any(LocalDate.class),
                        any(LocalDate.class),
                        eq(IssueStatus.ISSUED)
                );

        verify(bookIssueRepository)
                .save(bookIssue);

        verify(bookIssueMapper)
                .toResponse(bookIssue);
    }

    @Test
    void shouldThrowBookNotFoundExceptionWhenBookDoesNotExist() {

        // Arrange
        Long bookId = 999L;
        Long memberId = 1L;

        BookIssueRequest request = new BookIssueRequest(
                bookId,
                memberId
        );

        when(bookRepository.findById(bookId))
                .thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(
                BookNotFoundException.class,
                () -> bookIssueService.issueBook(request)
        );

        verify(bookRepository)
                .findById(bookId);

        verifyNoInteractions(
                memberRepository,
                bookIssueRepository,
                bookIssueMapper
        );
    }

    @Test
    void shouldThrowMemberNotFoundExceptionWhenMemberDoesNotExist() {

        // Arrange
        Long bookId = 101L;
        Long memberId = 999L;

        BookIssueRequest request = new BookIssueRequest(
                bookId,
                memberId
        );

        Book book = mock(Book.class);

        when(bookRepository.findById(bookId))
                .thenReturn(Optional.of(book));

        when(memberRepository.findById(memberId))
                .thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(
                MemberNotFoundException.class,
                () -> bookIssueService.issueBook(request)
        );

        verify(bookRepository)
                .findById(bookId);

        verify(memberRepository)
                .findById(memberId);

        verifyNoInteractions(
                bookIssueRepository,
                bookIssueMapper
        );
    }

    @Test
    void shouldThrowBookAlreadyIssuedExceptionWhenBookIsNotAvailable() {

        Long bookId = 101L;
        Long memberId = 1L;

        BookIssueRequest request = new BookIssueRequest(
                bookId,
                memberId
        );

        Book book = mock(Book.class);
        Member member = mock(Member.class);

        when(bookRepository.findById(bookId))
                .thenReturn(Optional.of(book));

        when(memberRepository.findById(memberId))
                .thenReturn(Optional.of(member));

        when(book.getStatus())
                .thenReturn(BookStatus.ISSUED);

        assertThrows(
                BookAlreadyIssuedException.class,
                () -> bookIssueService.issueBook(request)
        );

        verify(bookRepository)
                .findById(bookId);

        verify(memberRepository)
                .findById(memberId);

        verify(book, times(2))
                .getStatus();

        verifyNoInteractions(
                bookIssueRepository,
                bookIssueMapper
        );
    }

    // ============================================================
    // RETURN BOOK TESTS
    // ============================================================

    @Test
    void shouldReturnBookSuccessfully() {

        // Arrange
        Long issueId = 1L;

        BookIssue bookIssue = mock(BookIssue.class);
        Book book = mock(Book.class);
        BookIssueResponse response = mock(BookIssueResponse.class);

        when(bookIssueRepository.findById(issueId))
                .thenReturn(Optional.of(bookIssue));

        when(bookIssue.getIssueStatus())
                .thenReturn(IssueStatus.ISSUED);

        when(bookIssue.getBook())
                .thenReturn(book);

        when(bookIssueRepository.save(bookIssue))
                .thenReturn(bookIssue);

        when(bookIssueMapper.toResponse(bookIssue))
                .thenReturn(response);

        // Act
        BookIssueResponse result =
                bookIssueService.returnBook(issueId);

        // Assert
        assertSame(response, result);

        verify(bookIssueRepository)
                .findById(issueId);

        verify(bookIssue)
                .getIssueStatus();

        verify(bookIssue)
                .setReturnDate(any(LocalDate.class));

        verify(bookIssue)
                .setIssueStatus(IssueStatus.RETURNED);

        verify(bookIssue)
                .getBook();

        verify(book)
                .setStatus(BookStatus.AVAILABLE);

        verify(bookIssueRepository)
                .save(bookIssue);

        verify(bookIssueMapper)
                .toResponse(bookIssue);
    }

    @Test
    void shouldThrowBookIssueNotFoundExceptionWhenReturningNonExistingIssue() {

        // Arrange
        Long issueId = 999L;

        when(bookIssueRepository.findById(issueId))
                .thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(
                BookIssueNotFoundException.class,
                () -> bookIssueService.returnBook(issueId)
        );

        verify(bookIssueRepository)
                .findById(issueId);

        verifyNoInteractions(
                bookIssueMapper
        );
    }

    @Test
    void shouldThrowBookIssueNotFoundExceptionWhenIssueDoesNotExist() {

        // Arrange
        Long issueId = 999L;

        when(bookIssueRepository.findById(issueId))
                .thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(
                BookIssueNotFoundException.class,
                () -> bookIssueService.getBookIssueById(issueId)
        );

        verify(bookIssueRepository)
                .findById(issueId);

        verifyNoInteractions(
                bookIssueMapper
        );
    }

    @Test
    void shouldThrowBookAlreadyReturnedExceptionWhenIssueIsAlreadyReturned() {

        // Arrange
        Long issueId = 1L;

        BookIssue bookIssue = mock(BookIssue.class);

        when(bookIssueRepository.findById(issueId))
                .thenReturn(Optional.of(bookIssue));

        when(bookIssue.getIssueStatus())
                .thenReturn(IssueStatus.RETURNED);

        // Act & Assert
        assertThrows(
                BookAlreadyReturnedException.class,
                () -> bookIssueService.returnBook(issueId)
        );

        verify(bookIssueRepository)
                .findById(issueId);

        verify(bookIssue)
                .getIssueStatus();

        verifyNoMoreInteractions(bookIssue);

        verifyNoInteractions(
                bookIssueMapper
        );
    }

    // ============================================================
    // HISTORY TESTS
    // ============================================================

    @Test
    void shouldGetAllBookIssues() {

        // Arrange
        BookIssue issue1 = mock(BookIssue.class);
        BookIssue issue2 = mock(BookIssue.class);

        BookIssueResponse response1 = mock(BookIssueResponse.class);
        BookIssueResponse response2 = mock(BookIssueResponse.class);

        when(bookIssueRepository.findAll())
                .thenReturn(List.of(issue1, issue2));

        when(bookIssueMapper.toResponse(issue1))
                .thenReturn(response1);

        when(bookIssueMapper.toResponse(issue2))
                .thenReturn(response2);

        // Act
        List<BookIssueResponse> result =
                bookIssueService.getAllBookIssues();

        // Assert
        assertEquals(2, result.size());
        assertSame(response1, result.get(0));
        assertSame(response2, result.get(1));

        verify(bookIssueRepository)
                .findAll();

        verify(bookIssueMapper)
                .toResponse(issue1);

        verify(bookIssueMapper)
                .toResponse(issue2);
    }

    @Test
    void shouldGetBookIssueByIdSuccessfully() {

        // Arrange
        Long issueId = 1L;

        BookIssue bookIssue = mock(BookIssue.class);
        BookIssueResponse response = mock(BookIssueResponse.class);

        when(bookIssueRepository.findById(issueId))
                .thenReturn(Optional.of(bookIssue));

        when(bookIssueMapper.toResponse(bookIssue))
                .thenReturn(response);

        // Act
        BookIssueResponse result =
                bookIssueService.getBookIssueById(issueId);

        // Assert
        assertSame(response, result);

        verify(bookIssueRepository)
                .findById(issueId);

        verify(bookIssueMapper)
                .toResponse(bookIssue);
    }

    @Test
    void shouldGetBookIssueHistoryByMemberSuccessfully() {

        // Arrange
        Long memberId = 1L;

        Member member = mock(Member.class);
        BookIssue issue1 = mock(BookIssue.class);
        BookIssue issue2 = mock(BookIssue.class);

        BookIssueResponse response1 = mock(BookIssueResponse.class);
        BookIssueResponse response2 = mock(BookIssueResponse.class);

        when(memberRepository.findById(memberId))
                .thenReturn(Optional.of(member));

        when(
                bookIssueRepository
                        .findByMemberIdOrderByIssueDateDesc(memberId)
        ).thenReturn(List.of(issue1, issue2));

        when(bookIssueMapper.toResponse(issue1))
                .thenReturn(response1);

        when(bookIssueMapper.toResponse(issue2))
                .thenReturn(response2);

        // Act
        List<BookIssueResponse> result =
                bookIssueService.getBookIssueHistoryByMember(memberId);

        // Assert
        assertEquals(2, result.size());
        assertSame(response1, result.get(0));
        assertSame(response2, result.get(1));

        verify(memberRepository)
                .findById(memberId);

        verify(bookIssueRepository)
                .findByMemberIdOrderByIssueDateDesc(memberId);

        verify(bookIssueMapper)
                .toResponse(issue1);

        verify(bookIssueMapper)
                .toResponse(issue2);
    }

    @Test
    void shouldGetBookIssueHistoryByBookSuccessfully() {

        // Arrange
        Long bookId = 101L;

        Book book = mock(Book.class);
        BookIssue issue1 = mock(BookIssue.class);
        BookIssue issue2 = mock(BookIssue.class);

        BookIssueResponse response1 = mock(BookIssueResponse.class);
        BookIssueResponse response2 = mock(BookIssueResponse.class);

        when(bookRepository.findById(bookId))
                .thenReturn(Optional.of(book));

        when(
                bookIssueRepository
                        .findByBookIdOrderByIssueDateDesc(bookId)
        ).thenReturn(List.of(issue1, issue2));

        when(bookIssueMapper.toResponse(issue1))
                .thenReturn(response1);

        when(bookIssueMapper.toResponse(issue2))
                .thenReturn(response2);

        // Act
        List<BookIssueResponse> result =
                bookIssueService.getBookIssueHistoryByBook(bookId);

        // Assert
        assertEquals(2, result.size());
        assertSame(response1, result.get(0));
        assertSame(response2, result.get(1));

        verify(bookRepository)
                .findById(bookId);

        verify(bookIssueRepository)
                .findByBookIdOrderByIssueDateDesc(bookId);

        verify(bookIssueMapper)
                .toResponse(issue1);

        verify(bookIssueMapper)
                .toResponse(issue2);
    }

    @Test
    void shouldThrowMemberNotFoundExceptionWhenGettingBookIssueHistory() {

        // Arrange
        Long memberId = 999L;

        when(memberRepository.findById(memberId))
                .thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(
                MemberNotFoundException.class,
                () -> bookIssueService.getBookIssueHistoryByMember(memberId)
        );

        verify(memberRepository)
                .findById(memberId);

        verifyNoInteractions(
                bookIssueRepository,
                bookIssueMapper
        );
    }

    @Test
    void shouldThrowBookNotFoundExceptionWhenGettingBookIssueHistory() {

        // Arrange
        Long bookId = 999L;

        when(bookRepository.findById(bookId))
                .thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(
                BookNotFoundException.class,
                () -> bookIssueService.getBookIssueHistoryByBook(bookId)
        );

        verify(bookRepository)
                .findById(bookId);

        verifyNoInteractions(
                bookIssueRepository,
                bookIssueMapper
        );
    }

    @Test
    void shouldReturnEmptyListWhenNoBookIssuesExist() {

        // Arrange
        when(bookIssueRepository.findAll())
                .thenReturn(List.of());

        // Act
        List<BookIssueResponse> result =
                bookIssueService.getAllBookIssues();

        // Assert
        assertNotNull(result);
        assertTrue(result.isEmpty());

        verify(bookIssueRepository)
                .findAll();

        verifyNoInteractions(
                bookIssueMapper
        );
    }

    @Test
    void shouldReturnEmptyListWhenMemberHasNoIssueHistory() {

        // Arrange
        Long memberId = 999L;

        Member member = mock(Member.class);

        when(memberRepository.findById(memberId))
                .thenReturn(Optional.of(member));

        when(
                bookIssueRepository
                        .findByMemberIdOrderByIssueDateDesc(memberId)
        ).thenReturn(List.of());

        // Act
        List<BookIssueResponse> result =
                bookIssueService.getBookIssueHistoryByMember(memberId);

        // Assert
        assertNotNull(result);
        assertTrue(result.isEmpty());

        verify(memberRepository)
                .findById(memberId);

        verify(bookIssueRepository)
                .findByMemberIdOrderByIssueDateDesc(memberId);

        verifyNoInteractions(
                bookIssueMapper
        );
    }

    @Test
    void shouldReturnEmptyListWhenBookHasNoIssueHistory() {

        // Arrange
        Long bookId = 999L;

        Book book = mock(Book.class);

        when(bookRepository.findById(bookId))
                .thenReturn(Optional.of(book));

        when(
                bookIssueRepository
                        .findByBookIdOrderByIssueDateDesc(bookId)
        ).thenReturn(List.of());

        // Act
        List<BookIssueResponse> result =
                bookIssueService.getBookIssueHistoryByBook(bookId);

        // Assert
        assertNotNull(result);
        assertTrue(result.isEmpty());

        verify(bookRepository)
                .findById(bookId);

        verify(bookIssueRepository)
                .findByBookIdOrderByIssueDateDesc(bookId);

        verifyNoInteractions(
                bookIssueMapper
        );
    }

    @Test
    void shouldThrowMemberNotFoundExceptionWhenGettingBookIssueHistoryForNonExistingMember() {

        // Arrange
        Long memberId = 999L;

        when(memberRepository.findById(memberId))
                .thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(
                MemberNotFoundException.class,
                () -> bookIssueService.getBookIssueHistoryByMember(memberId)
        );

        verify(memberRepository)
                .findById(memberId);

        verifyNoInteractions(
                bookIssueRepository,
                bookIssueMapper
        );
    }

    @Test
    void shouldThrowBookNotFoundExceptionWhenGettingBookIssueHistoryForNonExistingBook() {

        // Arrange
        Long bookId = 999L;

        when(bookRepository.findById(bookId))
                .thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(
                BookNotFoundException.class,
                () -> bookIssueService.getBookIssueHistoryByBook(bookId)
        );

        verify(bookRepository)
                .findById(bookId);

        verifyNoInteractions(
                bookIssueRepository,
                bookIssueMapper
        );
    }

    @Test
    void shouldSetDueDateFourteenDaysAfterIssueDate() {

        // Arrange
        Long bookId = 101L;
        Long memberId = 1L;

        BookIssueRequest request = new BookIssueRequest(
                bookId,
                memberId
        );

        Book book = mock(Book.class);
        Member member = mock(Member.class);
        BookIssue bookIssue = mock(BookIssue.class);
        BookIssueResponse response = mock(BookIssueResponse.class);

        when(bookRepository.findById(bookId))
                .thenReturn(Optional.of(book));

        when(memberRepository.findById(memberId))
                .thenReturn(Optional.of(member));

        when(book.getStatus())
                .thenReturn(BookStatus.AVAILABLE);

        when(
                bookIssueMapper.toEntity(
                        eq(request),
                        eq(book),
                        eq(member),
                        any(LocalDate.class),
                        any(LocalDate.class),
                        eq(IssueStatus.ISSUED)
                )
        ).thenReturn(bookIssue);

        when(bookIssueRepository.save(bookIssue))
                .thenReturn(bookIssue);

        when(bookIssueMapper.toResponse(bookIssue))
                .thenReturn(response);

        // Act
        bookIssueService.issueBook(request);

        // Assert
        verify(bookIssueMapper).toEntity(
                eq(request),
                eq(book),
                eq(member),
                eq(LocalDate.now()),
                eq(LocalDate.now().plusDays(14)),
                eq(IssueStatus.ISSUED)
        );
    }

    @Test
    void shouldSetReturnDateToTodayWhenBookIsReturned() {

        // Arrange
        Long issueId = 1L;

        BookIssue bookIssue = mock(BookIssue.class);
        Book book = mock(Book.class);

        when(bookIssueRepository.findById(issueId))
                .thenReturn(Optional.of(bookIssue));

        when(bookIssue.getIssueStatus())
                .thenReturn(IssueStatus.ISSUED);

        when(bookIssue.getBook())
                .thenReturn(book);

        when(bookIssueRepository.save(bookIssue))
                .thenReturn(bookIssue);

        when(bookIssueMapper.toResponse(bookIssue))
                .thenReturn(mock(BookIssueResponse.class));

        // Act
        bookIssueService.returnBook(issueId);

        // Assert
        verify(bookIssue)
                .setReturnDate(LocalDate.now());

        verify(bookIssue)
                .setIssueStatus(IssueStatus.RETURNED);

        verify(book)
                .setStatus(BookStatus.AVAILABLE);

        verify(bookIssueRepository)
                .save(bookIssue);
    }

    // ============================================================
    // OVERDUE DERIVATION & RETURN FINE TESTS (DETERMINISTIC CLOCK)
    // ============================================================

    private BookIssueServiceImpl createDeterministicService(
            LocalDate fixedDate,
            BigDecimal dailyRate,
            int gracePeriodDays,
            BigDecimal maxAmount
    ) {
        Clock fixedClock = Clock.fixed(
                fixedDate.atStartOfDay(ZoneOffset.UTC).toInstant(),
                ZoneOffset.UTC
        );
        FineProperties properties = new FineProperties(dailyRate, gracePeriodDays, maxAmount);
        return new BookIssueServiceImpl(
                bookIssueRepository,
                bookRepository,
                memberRepository,
                new BookIssueMapper(),
                fixedClock,
                properties
        );
    }

    private BookIssue createRealBookIssue(
            Long issueId,
            LocalDate issueDate,
            LocalDate dueDate,
            LocalDate returnDate,
            IssueStatus status
    ) {
        Book book = new Book("Clean Code", "Robert C. Martin", "ISBN-123", BookCategory.PROGRAMMING);
        ReflectionTestUtils.setField(book, "id", 101L);
        book.setStatus(status == IssueStatus.RETURNED ? BookStatus.AVAILABLE : BookStatus.ISSUED);

        Member member = new Member("Aman", "aman@test.com", "9876543210", MembershipType.STUDENT);
        ReflectionTestUtils.setField(member, "id", 1L);

        BookIssue issue = new BookIssue(book, member, issueDate, dueDate, returnDate, status);
        ReflectionTestUtils.setField(issue, "id", issueId);
        return issue;
    }

    @Test
    void shouldDeriveOverdueStatusAndEstimatedFineOnReadWhenPastDueDate() {
        LocalDate today = LocalDate.of(2026, 9, 10);
        BookIssueServiceImpl service = createDeterministicService(
                today,
                new BigDecimal("5.00"),
                0,
                new BigDecimal("100.00")
        );

        BookIssue overdueIssue = createRealBookIssue(
                10L,
                LocalDate.of(2026, 8, 20),
                LocalDate.of(2026, 9, 3),
                null,
                IssueStatus.ISSUED
        );

        when(bookIssueRepository.findById(10L)).thenReturn(Optional.of(overdueIssue));

        BookIssueResponse response = service.getBookIssueById(10L);

        assertEquals(IssueStatus.OVERDUE, response.getIssueStatus());
        assertEquals(7, response.getOverdueDays());
        assertEquals(new BigDecimal("35.00"), response.getFineAmount());
        assertFalse(response.isFinePaid());
    }

    @Test
    void shouldKeepIssuedStatusOnReadWhenDueDateIsTodayOrFuture() {
        LocalDate today = LocalDate.of(2026, 9, 10);
        BookIssueServiceImpl service = createDeterministicService(
                today,
                new BigDecimal("5.00"),
                0,
                new BigDecimal("100.00")
        );

        BookIssue dueTodayIssue = createRealBookIssue(
                11L,
                LocalDate.of(2026, 8, 27),
                LocalDate.of(2026, 9, 10),
                null,
                IssueStatus.ISSUED
        );

        when(bookIssueRepository.findById(11L)).thenReturn(Optional.of(dueTodayIssue));

        BookIssueResponse response = service.getBookIssueById(11L);

        assertEquals(IssueStatus.ISSUED, response.getIssueStatus());
        assertEquals(0, response.getOverdueDays());
        assertEquals(new BigDecimal("0.00"), response.getFineAmount());
        assertFalse(response.isFinePaid());
    }

    @Test
    void shouldDeriveOverdueStatusInMemberHistoryRead() {
        LocalDate today = LocalDate.of(2026, 9, 10);
        BookIssueServiceImpl service = createDeterministicService(
                today,
                new BigDecimal("5.00"),
                0,
                new BigDecimal("100.00")
        );

        Member member = mock(Member.class);
        BookIssue overdueIssue = createRealBookIssue(
                12L,
                LocalDate.of(2026, 8, 20),
                LocalDate.of(2026, 9, 5),
                null,
                IssueStatus.ISSUED
        );

        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
        when(bookIssueRepository.findByMemberIdOrderByIssueDateDesc(1L))
                .thenReturn(List.of(overdueIssue));

        List<BookIssueResponse> history = service.getBookIssueHistoryByMember(1L);

        assertEquals(1, history.size());
        assertEquals(IssueStatus.OVERDUE, history.get(0).getIssueStatus());
        assertEquals(5, history.get(0).getOverdueDays());
        assertEquals(new BigDecimal("25.00"), history.get(0).getFineAmount());
    }

    @Test
    void shouldStoreZeroFineOnTimelyReturn() {
        LocalDate today = LocalDate.of(2026, 9, 10);
        BookIssueServiceImpl service = createDeterministicService(
                today,
                new BigDecimal("5.00"),
                2,
                new BigDecimal("100.00")
        );

        BookIssue issue = createRealBookIssue(
                13L,
                LocalDate.of(2026, 8, 27),
                LocalDate.of(2026, 9, 10),
                null,
                IssueStatus.ISSUED
        );

        when(bookIssueRepository.findById(13L)).thenReturn(Optional.of(issue));
        when(bookIssueRepository.save(issue)).thenReturn(issue);

        BookIssueResponse response = service.returnBook(13L);

        assertEquals(IssueStatus.RETURNED, response.getIssueStatus());
        assertEquals(today, response.getReturnDate());
        assertEquals(0, response.getOverdueDays());
        assertEquals(new BigDecimal("0.00"), response.getFineAmount());
        assertFalse(response.isFinePaid());
    }

    @Test
    void shouldStoreZeroFineWhenReturnedWithinGracePeriod() {
        LocalDate today = LocalDate.of(2026, 9, 12);
        BookIssueServiceImpl service = createDeterministicService(
                today,
                new BigDecimal("5.00"),
                2,
                new BigDecimal("100.00")
        );

        BookIssue issue = createRealBookIssue(
                14L,
                LocalDate.of(2026, 8, 27),
                LocalDate.of(2026, 9, 10),
                null,
                IssueStatus.ISSUED
        );

        when(bookIssueRepository.findById(14L)).thenReturn(Optional.of(issue));
        when(bookIssueRepository.save(issue)).thenReturn(issue);

        BookIssueResponse response = service.returnBook(14L);

        assertEquals(IssueStatus.RETURNED, response.getIssueStatus());
        assertEquals(0, response.getOverdueDays());
        assertEquals(new BigDecimal("0.00"), response.getFineAmount());
        assertFalse(response.isFinePaid());
    }

    @Test
    void shouldCalculateAndPersistFineAfterGracePeriodOnReturn() {
        LocalDate today = LocalDate.of(2026, 9, 15);
        BookIssueServiceImpl service = createDeterministicService(
                today,
                new BigDecimal("5.00"),
                2,
                new BigDecimal("100.00")
        );

        BookIssue issue = createRealBookIssue(
                15L,
                LocalDate.of(2026, 8, 27),
                LocalDate.of(2026, 9, 10),
                null,
                IssueStatus.ISSUED
        );

        when(bookIssueRepository.findById(15L)).thenReturn(Optional.of(issue));
        when(bookIssueRepository.save(issue)).thenReturn(issue);

        BookIssueResponse response = service.returnBook(15L);

        assertEquals(IssueStatus.RETURNED, response.getIssueStatus());
        assertEquals(today, response.getReturnDate());
        assertEquals(3, response.getOverdueDays());
        assertEquals(new BigDecimal("15.00"), response.getFineAmount());
        assertFalse(response.isFinePaid());
        assertEquals(3, issue.getOverdueDays());
        assertEquals(new BigDecimal("15.00"), issue.getFineAmount());
        assertFalse(issue.isFinePaid());
    }

    @Test
    void shouldCapFineAtConfiguredMaximumOnLateReturn() {
        LocalDate today = LocalDate.of(2026, 10, 30);
        BookIssueServiceImpl service = createDeterministicService(
                today,
                new BigDecimal("5.00"),
                0,
                new BigDecimal("100.00")
        );

        BookIssue issue = createRealBookIssue(
                16L,
                LocalDate.of(2026, 8, 27),
                LocalDate.of(2026, 9, 10),
                null,
                IssueStatus.ISSUED
        );

        when(bookIssueRepository.findById(16L)).thenReturn(Optional.of(issue));
        when(bookIssueRepository.save(issue)).thenReturn(issue);

        BookIssueResponse response = service.returnBook(16L);

        assertEquals(IssueStatus.RETURNED, response.getIssueStatus());
        assertEquals(50, response.getOverdueDays());
        assertEquals(new BigDecimal("100.00"), response.getFineAmount());
        assertFalse(response.isFinePaid());
    }

    @Test
    void shouldReturnPaginatedOverdueBookIssuesOrderedByDueDateAscending() {
        LocalDate today = LocalDate.of(2026, 9, 10);
        BookIssueServiceImpl service = createDeterministicService(
                today,
                new BigDecimal("5.00"),
                0,
                new BigDecimal("100.00")
        );

        BookIssue olderOverdue = createRealBookIssue(
                20L,
                LocalDate.of(2026, 8, 10),
                LocalDate.of(2026, 8, 24),
                null,
                IssueStatus.ISSUED
        );
        BookIssue newerOverdue = createRealBookIssue(
                21L,
                LocalDate.of(2026, 8, 20),
                LocalDate.of(2026, 9, 3),
                null,
                IssueStatus.ISSUED
        );

        Pageable requested = PageRequest.of(0, 20);
        Pageable expectedSort = PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "dueDate"));
        Page<BookIssue> page = new PageImpl<>(List.of(olderOverdue, newerOverdue), expectedSort, 2);

        when(bookIssueRepository.findByReturnDateIsNullAndDueDateBefore(eq(today), any(Pageable.class)))
                .thenReturn(page);

        BookIssuePageResponse result = service.getOverdueBookIssues(requested);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(bookIssueRepository).findByReturnDateIsNullAndDueDateBefore(eq(today), pageableCaptor.capture());
        assertEquals(Sort.by(Sort.Direction.ASC, "dueDate"), pageableCaptor.getValue().getSort());

        assertEquals(2, result.getContent().size());
        assertEquals(0, result.getPage());
        assertEquals(20, result.getSize());
        assertEquals(2, result.getTotalElements());
        assertEquals(1, result.getTotalPages());
        assertTrue(result.isFirst());
        assertTrue(result.isLast());

        assertEquals(IssueStatus.OVERDUE, result.getContent().get(0).getIssueStatus());
        assertEquals(17, result.getContent().get(0).getOverdueDays());
        assertEquals(new BigDecimal("85.00"), result.getContent().get(0).getFineAmount());

        assertEquals(IssueStatus.OVERDUE, result.getContent().get(1).getIssueStatus());
        assertEquals(7, result.getContent().get(1).getOverdueDays());
        assertEquals(new BigDecimal("35.00"), result.getContent().get(1).getFineAmount());
    }

    @Test
    void shouldFilterBookIssuesByStatusCorrectly() {
        LocalDate today = LocalDate.of(2026, 9, 10);
        BookIssueServiceImpl service = createDeterministicService(
                today,
                new BigDecimal("5.00"),
                0,
                new BigDecimal("100.00")
        );

        BookIssue overdueIssue = createRealBookIssue(
                30L,
                LocalDate.of(2026, 8, 20),
                LocalDate.of(2026, 9, 3),
                null,
                IssueStatus.ISSUED
        );
        BookIssue activeIssue = createRealBookIssue(
                31L,
                LocalDate.of(2026, 9, 1),
                LocalDate.of(2026, 9, 15),
                null,
                IssueStatus.ISSUED
        );
        BookIssue returnedIssue = createRealBookIssue(
                32L,
                LocalDate.of(2026, 8, 1),
                LocalDate.of(2026, 8, 15),
                LocalDate.of(2026, 8, 14),
                IssueStatus.RETURNED
        );

        when(bookIssueRepository.findByReturnDateIsNullAndDueDateBeforeOrderByDueDateAsc(today))
                .thenReturn(List.of(overdueIssue));
        when(bookIssueRepository.findByIssueStatusAndReturnDateIsNullAndDueDateGreaterThanEqual(IssueStatus.ISSUED, today))
                .thenReturn(List.of(activeIssue));
        when(bookIssueRepository.findByIssueStatus(IssueStatus.RETURNED))
                .thenReturn(List.of(returnedIssue));

        List<BookIssueResponse> overdueResult = service.getBookIssuesByStatus(IssueStatus.OVERDUE);
        List<BookIssueResponse> issuedResult = service.getBookIssuesByStatus(IssueStatus.ISSUED);
        List<BookIssueResponse> returnedResult = service.getBookIssuesByStatus(IssueStatus.RETURNED);

        assertEquals(1, overdueResult.size());
        assertEquals(IssueStatus.OVERDUE, overdueResult.get(0).getIssueStatus());
        assertEquals(7, overdueResult.get(0).getOverdueDays());

        assertEquals(1, issuedResult.size());
        assertEquals(IssueStatus.ISSUED, issuedResult.get(0).getIssueStatus());
        assertEquals(0, issuedResult.get(0).getOverdueDays());

        assertEquals(1, returnedResult.size());
        assertEquals(IssueStatus.RETURNED, returnedResult.get(0).getIssueStatus());
    }
}