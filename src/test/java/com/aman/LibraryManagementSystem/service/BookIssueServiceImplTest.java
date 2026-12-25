package com.aman.LibraryManagementSystem.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.aman.LibraryManagementSystem.config.CirculationProperties;
import com.aman.LibraryManagementSystem.config.FineProperties;
import com.aman.LibraryManagementSystem.dto.request.BookIssueRequest;
import com.aman.LibraryManagementSystem.dto.response.BookIssueResponse;
import com.aman.LibraryManagementSystem.dto.response.CursorPageResponse;
import com.aman.LibraryManagementSystem.dto.response.PageResponse;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.entity.BookIssue;
import com.aman.LibraryManagementSystem.entity.Fine;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.enums.FineStatus;
import com.aman.LibraryManagementSystem.enums.IssueStatus;
import com.aman.LibraryManagementSystem.enums.MemberStatus;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.exception.book.BookCopyNotFoundException;
import com.aman.LibraryManagementSystem.exception.book.BookNotFoundException;
import com.aman.LibraryManagementSystem.exception.issue.BookAlreadyIssuedException;
import com.aman.LibraryManagementSystem.exception.issue.BookAlreadyReturnedException;
import com.aman.LibraryManagementSystem.exception.issue.BookIssueNotFoundException;
import com.aman.LibraryManagementSystem.exception.issue.BorrowingLimitExceededException;
import com.aman.LibraryManagementSystem.exception.issue.CirculationBlockedException;
import com.aman.LibraryManagementSystem.exception.issue.RenewalNotAllowedException;
import com.aman.LibraryManagementSystem.exception.member.MemberNotActiveException;
import com.aman.LibraryManagementSystem.exception.member.MemberNotFoundException;
import com.aman.LibraryManagementSystem.exception.pagination.InvalidCursorException;
import com.aman.LibraryManagementSystem.exception.pagination.InvalidPaginationParameterException;
import com.aman.LibraryManagementSystem.mapper.BookIssueMapper;
import com.aman.LibraryManagementSystem.repository.BookCopyRepository;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import com.aman.LibraryManagementSystem.repository.FineRepository;
import com.aman.LibraryManagementSystem.repository.MemberRepository;
import com.aman.LibraryManagementSystem.service.impl.BookIssueServiceImpl;
import com.aman.LibraryManagementSystem.util.CursorCodec;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

@ExtendWith(MockitoExtension.class)
class BookIssueServiceImplTest {

    @Mock private BookIssueRepository bookIssueRepository;

    @Mock private BookRepository bookRepository;

    @Mock private BookCopyRepository bookCopyRepository;

    @Mock private MemberRepository memberRepository;

    @Mock private FineRepository fineRepository;

    @Mock private BookIssueMapper bookIssueMapper;

    private CirculationProperties circulationProperties;
    private FineProperties fineProperties;
    private FineCalculator fineCalculator;
    private Clock fixedClock;
    private BookIssueServiceImpl bookIssueService;

    @BeforeEach
    void setUp() {
        circulationProperties = new CirculationProperties();
        circulationProperties.getFine().setDailyRate(new BigDecimal("1.00"));
        circulationProperties.getFine().setGracePeriodDays(0);
        circulationProperties.getFine().setMaxCap(new BigDecimal("50.00"));
        fineProperties = new FineProperties();
        fineProperties.setMaxUnpaidBalance(new BigDecimal("10.00"));
        fineCalculator = new FineCalculator(circulationProperties);
        fixedClock = Clock.fixed(Instant.parse("2026-08-20T12:00:00Z"), ZoneId.of("UTC"));
        bookIssueService =
                new BookIssueServiceImpl(
                        bookIssueRepository,
                        bookRepository,
                        bookCopyRepository,
                        memberRepository,
                        fineRepository,
                        bookIssueMapper,
                        fineCalculator,
                        fineProperties,
                        fixedClock);
    }

    // ============================================================
    // ISSUE BOOK TESTS
    // ============================================================

    @Test
    void shouldIssueBookSuccessfully() {

        // Arrange
        Long bookId = 101L;
        Long memberId = 1L;

        BookIssueRequest request = new BookIssueRequest(bookId, memberId);

        Book book = mock(Book.class);
        BookCopy copy = mock(BookCopy.class);
        Member member = mock(Member.class);
        BookIssue bookIssue = mock(BookIssue.class);
        BookIssueResponse response = mock(BookIssueResponse.class);

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(book));

        when(memberRepository.findById(memberId)).thenReturn(Optional.of(member));

        when(bookCopyRepository.findByBookIdAndStatusForUpdate(
                        eq(bookId), eq(BookStatus.AVAILABLE), any(Pageable.class)))
                .thenReturn(List.of(copy));

        when(book.getId()).thenReturn(bookId);
        when(copy.getStatus()).thenReturn(BookStatus.ISSUED);
        when(bookCopyRepository.findByBookIdOrderByIdAsc(bookId)).thenReturn(List.of(copy));

        when(member.getStatus()).thenReturn(MemberStatus.ACTIVE);

        when(member.getMembershipType()).thenReturn(MembershipType.STUDENT);

        when(bookIssueRepository.countByMemberIdAndIssueStatusIn(
                        eq(memberId), eq(List.of(IssueStatus.ISSUED, IssueStatus.OVERDUE))))
                .thenReturn(0L);

        when(bookIssueMapper.toEntity(
                        eq(book),
                        eq(copy),
                        eq(member),
                        any(LocalDate.class),
                        any(LocalDate.class),
                        eq(IssueStatus.ISSUED)))
                .thenReturn(bookIssue);

        when(bookIssueRepository.save(bookIssue)).thenReturn(bookIssue);

        when(bookIssueMapper.toResponse(
                        eq(bookIssue), eq(0L), eq(new BigDecimal("0.00")), isNull()))
                .thenReturn(response);

        // Act
        BookIssueResponse result = bookIssueService.issueBook(request);

        // Assert
        assertSame(response, result);

        verify(bookRepository).findById(bookId);

        verify(memberRepository).findById(memberId);

        verify(copy).setStatus(BookStatus.ISSUED);

        verify(bookCopyRepository).save(copy);

        verify(book).setStatus(BookStatus.ISSUED);

        verify(bookIssueMapper)
                .toEntity(
                        eq(book),
                        eq(copy),
                        eq(member),
                        any(LocalDate.class),
                        any(LocalDate.class),
                        eq(IssueStatus.ISSUED));

        verify(bookIssueRepository).save(bookIssue);

        verify(bookIssueMapper)
                .toResponse(eq(bookIssue), eq(0L), eq(new BigDecimal("0.00")), isNull());
    }

    @Test
    void shouldThrowBookNotFoundExceptionWhenBookDoesNotExist() {

        // Arrange
        Long bookId = 999L;
        Long memberId = 1L;

        BookIssueRequest request = new BookIssueRequest(bookId, memberId);

        when(bookRepository.findById(bookId)).thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(BookNotFoundException.class, () -> bookIssueService.issueBook(request));

        verify(bookRepository).findById(bookId);

        verifyNoInteractions(memberRepository, bookIssueRepository, bookIssueMapper);
    }

    @Test
    void shouldThrowMemberNotFoundExceptionWhenMemberDoesNotExist() {

        // Arrange
        Long bookId = 101L;
        Long memberId = 999L;

        BookIssueRequest request = new BookIssueRequest(bookId, memberId);

        Book book = mock(Book.class);

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(book));

        when(memberRepository.findById(memberId)).thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(MemberNotFoundException.class, () -> bookIssueService.issueBook(request));

        verify(bookRepository).findById(bookId);

        verify(memberRepository).findById(memberId);

        verifyNoInteractions(bookIssueRepository, bookIssueMapper);
    }

    @Test
    void shouldThrowBookAlreadyIssuedExceptionWhenBookIsNotAvailable() {

        Long bookId = 101L;
        Long memberId = 1L;

        BookIssueRequest request = new BookIssueRequest(bookId, memberId);

        Book book = mock(Book.class);
        Member member = mock(Member.class);

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(book));

        when(memberRepository.findById(memberId)).thenReturn(Optional.of(member));

        when(bookCopyRepository.findByBookIdAndStatusForUpdate(
                        eq(bookId), eq(BookStatus.AVAILABLE), any(Pageable.class)))
                .thenReturn(List.of());

        assertThrows(BookAlreadyIssuedException.class, () -> bookIssueService.issueBook(request));

        verify(bookRepository).findById(bookId);

        verify(memberRepository).findById(memberId);

        verify(bookCopyRepository)
                .findByBookIdAndStatusForUpdate(
                        eq(bookId), eq(BookStatus.AVAILABLE), any(Pageable.class));

        verifyNoInteractions(bookIssueRepository, bookIssueMapper);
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

        when(bookIssueRepository.findById(issueId)).thenReturn(Optional.of(bookIssue));

        when(bookIssue.getIssueStatus()).thenReturn(IssueStatus.ISSUED);

        when(bookIssue.getBook()).thenReturn(book);

        when(bookIssueRepository.save(bookIssue)).thenReturn(bookIssue);

        when(bookIssueMapper.toResponse(
                        eq(bookIssue), eq(0L), eq(new BigDecimal("0.00")), isNull()))
                .thenReturn(response);

        // Act
        BookIssueResponse result = bookIssueService.returnBook(issueId);

        // Assert
        assertSame(response, result);

        verify(bookIssueRepository).findById(issueId);

        verify(bookIssue).getIssueStatus();

        verify(bookIssue).setReturnDate(any(LocalDate.class));

        verify(bookIssue).setIssueStatus(IssueStatus.RETURNED);

        verify(bookIssue).getBook();

        verify(book).setStatus(BookStatus.AVAILABLE);

        verify(bookIssueRepository).save(bookIssue);

        verify(bookIssueMapper)
                .toResponse(eq(bookIssue), eq(0L), eq(new BigDecimal("0.00")), isNull());
    }

    @Test
    void shouldThrowBookIssueNotFoundExceptionWhenReturningNonExistingIssue() {

        // Arrange
        Long issueId = 999L;

        when(bookIssueRepository.findById(issueId)).thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(BookIssueNotFoundException.class, () -> bookIssueService.returnBook(issueId));

        verify(bookIssueRepository).findById(issueId);

        verifyNoInteractions(bookIssueMapper);
    }

    @Test
    void shouldThrowBookIssueNotFoundExceptionWhenIssueDoesNotExist() {

        // Arrange
        Long issueId = 999L;

        when(bookIssueRepository.findById(issueId)).thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(
                BookIssueNotFoundException.class, () -> bookIssueService.getBookIssueById(issueId));

        verify(bookIssueRepository).findById(issueId);

        verifyNoInteractions(bookIssueMapper);
    }

    @Test
    void shouldThrowBookAlreadyReturnedExceptionWhenIssueIsAlreadyReturned() {

        // Arrange
        Long issueId = 1L;

        BookIssue bookIssue = mock(BookIssue.class);

        when(bookIssueRepository.findById(issueId)).thenReturn(Optional.of(bookIssue));

        when(bookIssue.getIssueStatus()).thenReturn(IssueStatus.RETURNED);

        // Act & Assert
        assertThrows(
                BookAlreadyReturnedException.class, () -> bookIssueService.returnBook(issueId));

        verify(bookIssueRepository).findById(issueId);

        verify(bookIssue).getIssueStatus();

        verifyNoMoreInteractions(bookIssue);

        verifyNoInteractions(bookIssueMapper);
    }

    // ============================================================
    // HISTORY TESTS
    // ============================================================

    @Test
    void shouldGetAllBookIssues() {

        // Arrange
        Pageable pageable = PageRequest.of(0, 20);
        BookIssue issue1 = mock(BookIssue.class);
        BookIssue issue2 = mock(BookIssue.class);

        BookIssueResponse response1 = mock(BookIssueResponse.class);
        BookIssueResponse response2 = mock(BookIssueResponse.class);

        Page<BookIssue> page = new PageImpl<>(List.of(issue1, issue2), pageable, 2);

        when(bookIssueRepository.findAll(pageable)).thenReturn(page);

        when(bookIssueMapper.toResponse(eq(issue1), eq(0L), eq(new BigDecimal("0.00")), isNull()))
                .thenReturn(response1);

        when(bookIssueMapper.toResponse(eq(issue2), eq(0L), eq(new BigDecimal("0.00")), isNull()))
                .thenReturn(response2);

        // Act
        PageResponse<BookIssueResponse> result = bookIssueService.getAllBookIssues(pageable);

        // Assert
        assertEquals(2, result.getContent().size());
        assertSame(response1, result.getContent().getFirst());
        assertSame(response2, result.getContent().get(1));
        assertEquals(0, result.getPage());
        assertEquals(20, result.getSize());
        assertEquals(2, result.getTotalElements());
        assertEquals(1, result.getTotalPages());
        assertTrue(result.isFirst());
        assertTrue(result.isLast());

        verify(bookIssueRepository).findAll(pageable);
    }

    @Test
    void shouldGetAllBookIssuesWithCursorPagination() {
        BookIssue issue1 = mock(BookIssue.class);
        BookIssue issue2 = mock(BookIssue.class);
        BookIssueResponse response1 = mock(BookIssueResponse.class);
        BookIssueResponse response2 = mock(BookIssueResponse.class);

        when(bookIssueRepository.findFirstPage(PageRequest.of(0, CursorCodec.DEFAULT_LIMIT + 1)))
                .thenReturn(List.of(issue1, issue2));
        when(bookIssueMapper.toResponse(eq(issue1), eq(0L), eq(new BigDecimal("0.00")), isNull()))
                .thenReturn(response1);
        when(bookIssueMapper.toResponse(eq(issue2), eq(0L), eq(new BigDecimal("0.00")), isNull()))
                .thenReturn(response2);

        CursorPageResponse<BookIssueResponse> result =
                bookIssueService.getAllBookIssues(null, null);

        assertEquals(2, result.getSize());
        assertFalse(result.isHasNext());
        assertNull(result.getNextCursor());
        assertSame(response1, result.getContent().get(0));
        assertSame(response2, result.getContent().get(1));

        verify(bookIssueRepository).findFirstPage(PageRequest.of(0, CursorCodec.DEFAULT_LIMIT + 1));
    }

    @Test
    void shouldReturnHasNextAndEncodeTieBreakerCursorForAllBookIssues() {
        LocalDate sameDate = LocalDate.of(2026, 8, 13);

        BookIssue issue1 = mock(BookIssue.class);
        BookIssue issue2 = mock(BookIssue.class);
        BookIssue issue3 = mock(BookIssue.class);
        when(issue2.getIssueDate()).thenReturn(sameDate);
        when(issue2.getId()).thenReturn(15L);

        BookIssueResponse response1 = mock(BookIssueResponse.class);
        BookIssueResponse response2 = mock(BookIssueResponse.class);

        when(bookIssueRepository.findFirstPage(PageRequest.of(0, 3)))
                .thenReturn(List.of(issue1, issue2, issue3));
        when(bookIssueMapper.toResponse(eq(issue1), eq(0L), eq(new BigDecimal("0.00")), isNull()))
                .thenReturn(response1);
        when(bookIssueMapper.toResponse(eq(issue2), eq(0L), eq(new BigDecimal("0.00")), isNull()))
                .thenReturn(response2);

        CursorPageResponse<BookIssueResponse> page = bookIssueService.getAllBookIssues(null, 2);

        assertEquals(2, page.getSize());
        assertTrue(page.isHasNext());
        assertEquals(CursorCodec.encodeBookIssueCursor(sameDate, 15L), page.getNextCursor());
        verify(bookIssueMapper, never()).toResponse(eq(issue3), any(), any(), any());
    }

    @Test
    void shouldUseDecodedCursorAndCapLimitWhenGettingNextBookIssuesPage() {
        LocalDate cursorDate = LocalDate.of(2026, 8, 13);
        String cursor = CursorCodec.encodeBookIssueCursor(cursorDate, 15L);

        when(bookIssueRepository.findNextPage(
                        cursorDate, 15L, PageRequest.of(0, CursorCodec.MAX_LIMIT + 1)))
                .thenReturn(List.of());

        CursorPageResponse<BookIssueResponse> page = bookIssueService.getAllBookIssues(cursor, 999);

        assertTrue(page.getContent().isEmpty());
        assertFalse(page.isHasNext());
        assertNull(page.getNextCursor());

        verify(bookIssueRepository)
                .findNextPage(cursorDate, 15L, PageRequest.of(0, CursorCodec.MAX_LIMIT + 1));
    }

    @Test
    void shouldRejectInvalidCursorAndInvalidLimitWithoutQueryingRepositories() {
        assertThrows(
                InvalidCursorException.class,
                () -> bookIssueService.getAllBookIssues("invalid!", 10));
        assertThrows(
                InvalidCursorException.class,
                () ->
                        bookIssueService.getBookIssueHistoryByMember(
                                1L, CursorCodec.encodeMemberCursor(1L), 10));
        assertThrows(
                InvalidPaginationParameterException.class,
                () -> bookIssueService.getBookIssueHistoryByBook(101L, null, 0));

        verifyNoInteractions(
                bookIssueRepository, memberRepository, bookRepository, bookIssueMapper);
    }

    @Test
    void shouldGetBookIssueByIdSuccessfully() {

        // Arrange
        Long issueId = 1L;

        BookIssue bookIssue = mock(BookIssue.class);
        BookIssueResponse response = mock(BookIssueResponse.class);

        when(bookIssueRepository.findById(issueId)).thenReturn(Optional.of(bookIssue));

        when(bookIssueMapper.toResponse(
                        eq(bookIssue), eq(0L), eq(new BigDecimal("0.00")), isNull()))
                .thenReturn(response);

        // Act
        BookIssueResponse result = bookIssueService.getBookIssueById(issueId);

        // Assert
        assertSame(response, result);

        verify(bookIssueRepository).findById(issueId);

        verify(bookIssueMapper)
                .toResponse(eq(bookIssue), eq(0L), eq(new BigDecimal("0.00")), isNull());
    }

    @Test
    void shouldGetBookIssueHistoryByMemberSuccessfully() {

        // Arrange
        Long memberId = 1L;
        Pageable pageable = PageRequest.of(0, 20);

        Member member = mock(Member.class);
        BookIssue issue1 = mock(BookIssue.class);
        BookIssue issue2 = mock(BookIssue.class);

        BookIssueResponse response1 = mock(BookIssueResponse.class);
        BookIssueResponse response2 = mock(BookIssueResponse.class);

        Page<BookIssue> page = new PageImpl<>(List.of(issue1, issue2), pageable, 2);

        when(memberRepository.findById(memberId)).thenReturn(Optional.of(member));

        when(bookIssueRepository.findByMemberIdOrderByIssueDateDesc(memberId, pageable))
                .thenReturn(page);

        when(bookIssueMapper.toResponse(eq(issue1), eq(0L), eq(new BigDecimal("0.00")), isNull()))
                .thenReturn(response1);

        when(bookIssueMapper.toResponse(eq(issue2), eq(0L), eq(new BigDecimal("0.00")), isNull()))
                .thenReturn(response2);

        // Act
        PageResponse<BookIssueResponse> result =
                bookIssueService.getBookIssueHistoryByMember(memberId, pageable);

        // Assert
        assertEquals(2, result.getContent().size());
        assertSame(response1, result.getContent().getFirst());
        assertSame(response2, result.getContent().get(1));
        assertEquals(0, result.getPage());
        assertEquals(20, result.getSize());
        assertEquals(2, result.getTotalElements());
        assertEquals(1, result.getTotalPages());
        assertTrue(result.isFirst());
        assertTrue(result.isLast());

        verify(memberRepository).findById(memberId);

        verify(bookIssueRepository).findByMemberIdOrderByIssueDateDesc(memberId, pageable);
    }

    @Test
    void shouldGetBookIssueHistoryByBookSuccessfully() {

        // Arrange
        Long bookId = 101L;
        Pageable pageable = PageRequest.of(0, 20);

        Book book = mock(Book.class);
        BookIssue issue1 = mock(BookIssue.class);
        BookIssue issue2 = mock(BookIssue.class);

        BookIssueResponse response1 = mock(BookIssueResponse.class);
        BookIssueResponse response2 = mock(BookIssueResponse.class);

        Page<BookIssue> page = new PageImpl<>(List.of(issue1, issue2), pageable, 2);

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(book));

        when(bookIssueRepository.findByBookIdOrderByIssueDateDesc(bookId, pageable))
                .thenReturn(page);

        when(bookIssueMapper.toResponse(eq(issue1), eq(0L), eq(new BigDecimal("0.00")), isNull()))
                .thenReturn(response1);

        when(bookIssueMapper.toResponse(eq(issue2), eq(0L), eq(new BigDecimal("0.00")), isNull()))
                .thenReturn(response2);

        // Act
        PageResponse<BookIssueResponse> result =
                bookIssueService.getBookIssueHistoryByBook(bookId, pageable);

        // Assert
        assertEquals(2, result.getContent().size());
        assertSame(response1, result.getContent().getFirst());
        assertSame(response2, result.getContent().get(1));
        assertEquals(0, result.getPage());
        assertEquals(20, result.getSize());
        assertEquals(2, result.getTotalElements());
        assertEquals(1, result.getTotalPages());
        assertTrue(result.isFirst());
        assertTrue(result.isLast());

        verify(bookRepository).findById(bookId);

        verify(bookIssueRepository).findByBookIdOrderByIssueDateDesc(bookId, pageable);
    }

    @Test
    void shouldThrowMemberNotFoundExceptionWhenGettingBookIssueHistory() {

        // Arrange
        Long memberId = 999L;
        Pageable pageable = PageRequest.of(0, 20);

        when(memberRepository.findById(memberId)).thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(
                MemberNotFoundException.class,
                () -> bookIssueService.getBookIssueHistoryByMember(memberId, pageable));

        verify(memberRepository).findById(memberId);

        verifyNoInteractions(bookIssueRepository, bookIssueMapper);
    }

    @Test
    void shouldThrowBookNotFoundExceptionWhenGettingBookIssueHistory() {

        // Arrange
        Long bookId = 999L;
        Pageable pageable = PageRequest.of(0, 20);

        when(bookRepository.findById(bookId)).thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(
                BookNotFoundException.class,
                () -> bookIssueService.getBookIssueHistoryByBook(bookId, pageable));

        verify(bookRepository).findById(bookId);

        verifyNoInteractions(bookIssueRepository, bookIssueMapper);
    }

    @Test
    void shouldReturnEmptyListWhenNoBookIssuesExist() {

        // Arrange
        Pageable pageable = PageRequest.of(0, 20);
        when(bookIssueRepository.findAll(pageable)).thenReturn(Page.empty(pageable));

        // Act
        PageResponse<BookIssueResponse> result = bookIssueService.getAllBookIssues(pageable);

        // Assert
        assertNotNull(result);
        assertTrue(result.getContent().isEmpty());
        assertEquals(0, result.getTotalElements());
        assertEquals(0, result.getTotalPages());
        assertTrue(result.isFirst());
        assertTrue(result.isLast());

        verify(bookIssueRepository).findAll(pageable);

        verifyNoInteractions(bookIssueMapper);
    }

    @Test
    void shouldReturnEmptyCursorPageWhenNoBookIssuesExist() {
        when(bookIssueRepository.findFirstPage(PageRequest.of(0, CursorCodec.DEFAULT_LIMIT + 1)))
                .thenReturn(List.of());

        CursorPageResponse<BookIssueResponse> result =
                bookIssueService.getAllBookIssues(null, null);

        assertNotNull(result);
        assertTrue(result.getContent().isEmpty());
        assertEquals(0, result.getSize());
        assertFalse(result.isHasNext());
        assertNull(result.getNextCursor());

        verify(bookIssueRepository).findFirstPage(PageRequest.of(0, CursorCodec.DEFAULT_LIMIT + 1));
        verifyNoInteractions(bookIssueMapper);
    }

    @Test
    void shouldReturnEmptyListWhenMemberHasNoIssueHistory() {

        // Arrange
        Long memberId = 999L;
        Pageable pageable = PageRequest.of(0, 20);

        Member member = mock(Member.class);

        when(memberRepository.findById(memberId)).thenReturn(Optional.of(member));

        when(bookIssueRepository.findByMemberIdOrderByIssueDateDesc(memberId, pageable))
                .thenReturn(Page.empty(pageable));

        // Act
        PageResponse<BookIssueResponse> result =
                bookIssueService.getBookIssueHistoryByMember(memberId, pageable);

        // Assert
        assertNotNull(result);
        assertTrue(result.getContent().isEmpty());
        assertEquals(0, result.getTotalElements());
        assertTrue(result.isFirst());
        assertTrue(result.isLast());

        verify(memberRepository).findById(memberId);

        verify(bookIssueRepository).findByMemberIdOrderByIssueDateDesc(memberId, pageable);

        verifyNoInteractions(bookIssueMapper);
    }

    @Test
    void shouldReturnEmptyListWhenBookHasNoIssueHistory() {

        // Arrange
        Long bookId = 999L;
        Pageable pageable = PageRequest.of(0, 20);

        Book book = mock(Book.class);

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(book));

        when(bookIssueRepository.findByBookIdOrderByIssueDateDesc(bookId, pageable))
                .thenReturn(Page.empty(pageable));

        // Act
        PageResponse<BookIssueResponse> result =
                bookIssueService.getBookIssueHistoryByBook(bookId, pageable);

        // Assert
        assertNotNull(result);
        assertTrue(result.getContent().isEmpty());
        assertEquals(0, result.getTotalElements());
        assertTrue(result.isFirst());
        assertTrue(result.isLast());

        verify(bookRepository).findById(bookId);

        verify(bookIssueRepository).findByBookIdOrderByIssueDateDesc(bookId, pageable);

        verifyNoInteractions(bookIssueMapper);
    }

    @Test
    void shouldSetDueDateFourteenDaysAfterIssueDate() {

        // Arrange
        Long bookId = 101L;
        Long memberId = 1L;

        BookIssueRequest request = new BookIssueRequest(bookId, memberId);

        Book book = mock(Book.class);
        BookCopy copy = mock(BookCopy.class);
        Member member = mock(Member.class);
        BookIssue bookIssue = mock(BookIssue.class);
        BookIssueResponse response = mock(BookIssueResponse.class);

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(book));

        when(memberRepository.findById(memberId)).thenReturn(Optional.of(member));

        when(bookCopyRepository.findByBookIdAndStatusForUpdate(
                        eq(bookId), eq(BookStatus.AVAILABLE), any(Pageable.class)))
                .thenReturn(List.of(copy));

        when(book.getId()).thenReturn(bookId);
        when(copy.getStatus()).thenReturn(BookStatus.ISSUED);
        when(bookCopyRepository.findByBookIdOrderByIdAsc(bookId)).thenReturn(List.of(copy));

        when(member.getStatus()).thenReturn(MemberStatus.ACTIVE);

        when(member.getMembershipType()).thenReturn(MembershipType.STUDENT);

        when(bookIssueRepository.countByMemberIdAndIssueStatusIn(
                        eq(memberId), eq(List.of(IssueStatus.ISSUED, IssueStatus.OVERDUE))))
                .thenReturn(0L);

        when(bookIssueMapper.toEntity(
                        eq(book),
                        eq(copy),
                        eq(member),
                        any(LocalDate.class),
                        any(LocalDate.class),
                        eq(IssueStatus.ISSUED)))
                .thenReturn(bookIssue);

        when(bookIssueRepository.save(bookIssue)).thenReturn(bookIssue);

        when(bookIssueMapper.toResponse(
                        eq(bookIssue), eq(0L), eq(new BigDecimal("0.00")), isNull()))
                .thenReturn(response);

        // Act
        bookIssueService.issueBook(request);

        // Assert
        LocalDate expectedToday = LocalDate.now(fixedClock);
        verify(bookIssueMapper)
                .toEntity(
                        eq(book),
                        eq(copy),
                        eq(member),
                        eq(expectedToday),
                        eq(expectedToday.plusDays(14)),
                        eq(IssueStatus.ISSUED));
    }

    @Test
    void shouldSetReturnDateToTodayWhenBookIsReturned() {

        // Arrange
        Long issueId = 1L;

        BookIssue bookIssue = mock(BookIssue.class);
        Book book = mock(Book.class);

        when(bookIssueRepository.findById(issueId)).thenReturn(Optional.of(bookIssue));

        when(bookIssue.getIssueStatus()).thenReturn(IssueStatus.ISSUED);

        when(bookIssue.getBook()).thenReturn(book);

        when(bookIssueRepository.save(bookIssue)).thenReturn(bookIssue);

        when(bookIssueMapper.toResponse(
                        eq(bookIssue), eq(0L), eq(new BigDecimal("0.00")), isNull()))
                .thenReturn(mock(BookIssueResponse.class));

        // Act
        bookIssueService.returnBook(issueId);

        // Assert
        verify(bookIssue).setReturnDate(LocalDate.now(fixedClock));

        verify(bookIssue).setIssueStatus(IssueStatus.RETURNED);

        verify(book).setStatus(BookStatus.AVAILABLE);

        verify(bookIssueRepository).save(bookIssue);

        verifyNoInteractions(fineRepository);
    }

    @Test
    void shouldAssessCappedFineAndPersistUnpaidLedgerEntryOnLateReturn() {
        circulationProperties.getFine().setDailyRate(new BigDecimal("2.00"));
        circulationProperties.getFine().setGracePeriodDays(1);
        circulationProperties.getFine().setMaxCap(new BigDecimal("10.00"));

        Long issueId = 5L;
        Book book = mock(Book.class);
        Member member = mock(Member.class);
        BookIssue bookIssue =
                new BookIssue(
                        book,
                        member,
                        LocalDate.of(2026, 7, 25),
                        LocalDate.of(
                                2026, 8,
                                8), // 12 days past due on 2026-08-20 -> 11 billable days -> $22
                        // capped at $10
                        null,
                        IssueStatus.OVERDUE);
        BookIssueResponse expectedResponse = mock(BookIssueResponse.class);

        when(bookIssueRepository.findById(issueId)).thenReturn(Optional.of(bookIssue));
        when(bookIssueRepository.save(bookIssue)).thenReturn(bookIssue);
        when(fineRepository.save(any(Fine.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookIssueMapper.toResponse(
                        eq(bookIssue), eq(11L), eq(new BigDecimal("10.00")), eq(FineStatus.UNPAID)))
                .thenReturn(expectedResponse);

        BookIssueResponse result = bookIssueService.returnBook(issueId);

        assertSame(expectedResponse, result);
        assertEquals(IssueStatus.RETURNED, bookIssue.getIssueStatus());
        assertEquals(LocalDate.of(2026, 8, 20), bookIssue.getReturnDate());
        assertEquals(11L, bookIssue.getOverdueDays());
        assertEquals(new BigDecimal("10.00"), bookIssue.getFineAmount());
        verify(book).setStatus(BookStatus.AVAILABLE);

        ArgumentCaptor<Fine> fineCaptor = ArgumentCaptor.forClass(Fine.class);
        verify(fineRepository).save(fineCaptor.capture());
        Fine persistedFine = fineCaptor.getValue();
        assertSame(bookIssue, persistedFine.getBookIssue());
        assertSame(member, persistedFine.getMember());
        assertEquals(11L, persistedFine.getOverdueDays());
        assertEquals(new BigDecimal("10.00"), persistedFine.getAmount());
        assertEquals(FineStatus.UNPAID, persistedFine.getStatus());
        assertEquals(LocalDate.of(2026, 8, 20), persistedFine.getAssessedDate());
    }

    @Test
    void shouldCreateNoFineWhenReturnedWithinGracePeriod() {
        circulationProperties.getFine().setDailyRate(new BigDecimal("2.00"));
        circulationProperties.getFine().setGracePeriodDays(3);

        Long issueId = 6L;
        Book book = mock(Book.class);
        Member member = mock(Member.class);
        BookIssue bookIssue =
                new BookIssue(
                        book,
                        member,
                        LocalDate.of(2026, 8, 4),
                        LocalDate.of(2026, 8, 18), // 2 days late <= 3 day grace period
                        null,
                        IssueStatus.OVERDUE);
        BookIssueResponse expectedResponse = mock(BookIssueResponse.class);

        when(bookIssueRepository.findById(issueId)).thenReturn(Optional.of(bookIssue));
        when(bookIssueRepository.save(bookIssue)).thenReturn(bookIssue);
        when(bookIssueMapper.toResponse(
                        eq(bookIssue), eq(0L), eq(new BigDecimal("0.00")), isNull()))
                .thenReturn(expectedResponse);

        BookIssueResponse result = bookIssueService.returnBook(issueId);

        assertSame(expectedResponse, result);
        assertEquals(0L, bookIssue.getOverdueDays());
        assertEquals(new BigDecimal("0.00"), bookIssue.getFineAmount());
        verifyNoInteractions(fineRepository);
    }

    @Test
    void shouldComputeLiveOverdueDaysAndAccruedFineForActiveOverdueLoan() {
        circulationProperties.getFine().setDailyRate(new BigDecimal("1.50"));
        circulationProperties.getFine().setGracePeriodDays(0);

        Long issueId = 7L;
        BookIssue activeOverdue =
                new BookIssue(
                        mock(Book.class),
                        mock(Member.class),
                        LocalDate.of(2026, 8, 2),
                        LocalDate.of(2026, 8, 16), // 4 days overdue on 2026-08-20 -> $6.00
                        null,
                        IssueStatus.OVERDUE);
        BookIssueResponse expectedResponse = mock(BookIssueResponse.class);

        when(bookIssueRepository.findById(issueId)).thenReturn(Optional.of(activeOverdue));
        when(bookIssueMapper.toResponse(
                        eq(activeOverdue),
                        eq(4L),
                        eq(new BigDecimal("6.00")),
                        eq(FineStatus.UNPAID)))
                .thenReturn(expectedResponse);

        BookIssueResponse result = bookIssueService.getBookIssueById(issueId);

        assertSame(expectedResponse, result);
    }

    @Test
    void shouldDefaultOverdueIssuesQuerySortToDueDateAsc() {
        Pageable unsorted = PageRequest.of(0, 10);
        when(bookIssueRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(Page.empty());

        bookIssueService.getOverdueBookIssues(unsorted);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(bookIssueRepository).findAll(any(Specification.class), pageableCaptor.capture());

        Sort.Order order = pageableCaptor.getValue().getSort().getOrderFor("dueDate");
        assertNotNull(order);
        assertEquals(Sort.Direction.ASC, order.getDirection());
    }

    @Test
    void shouldIssueSpecificRequestedCopyWhenAvailable() {
        Long bookId = 101L;
        Long memberId = 1L;
        Long copyId = 55L;

        BookIssueRequest request = new BookIssueRequest(bookId, memberId, copyId);

        Book book = mock(Book.class);
        BookCopy copy = mock(BookCopy.class);
        Member member = mock(Member.class);
        BookIssue bookIssue = mock(BookIssue.class);
        BookIssueResponse response = mock(BookIssueResponse.class);

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(book));
        when(memberRepository.findById(memberId)).thenReturn(Optional.of(member));
        when(bookCopyRepository.findByIdAndBookIdForUpdate(copyId, bookId))
                .thenReturn(Optional.of(copy));
        when(copy.getStatus()).thenReturn(BookStatus.AVAILABLE);
        when(member.getStatus()).thenReturn(MemberStatus.ACTIVE);
        when(member.getMembershipType()).thenReturn(MembershipType.STUDENT);
        when(bookIssueRepository.countByMemberIdAndIssueStatusIn(
                        eq(memberId), eq(List.of(IssueStatus.ISSUED, IssueStatus.OVERDUE))))
                .thenReturn(0L);
        when(book.getId()).thenReturn(bookId);
        when(bookCopyRepository.findByBookIdOrderByIdAsc(bookId)).thenReturn(List.of(copy));
        when(bookIssueMapper.toEntity(
                        eq(book), eq(copy), eq(member), any(), any(), eq(IssueStatus.ISSUED)))
                .thenReturn(bookIssue);
        when(bookIssueRepository.save(bookIssue)).thenReturn(bookIssue);
        when(bookIssueMapper.toResponse(
                        eq(bookIssue), eq(0L), eq(new BigDecimal("0.00")), isNull()))
                .thenReturn(response);

        BookIssueResponse result = bookIssueService.issueBook(request);

        assertSame(response, result);
        verify(copy).setStatus(BookStatus.ISSUED);
        verify(bookCopyRepository).save(copy);
    }

    @Test
    void shouldUseTierPolicyLoanDurationWhenIssuingBookToFaculty() {
        Long bookId = 101L;
        Long memberId = 2L;
        BookIssueRequest request = new BookIssueRequest(bookId, memberId);

        Book book = mock(Book.class);
        BookCopy copy = mock(BookCopy.class);
        Member member = mock(Member.class);
        BookIssue bookIssue = mock(BookIssue.class);
        BookIssueResponse response = mock(BookIssueResponse.class);

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(book));
        when(memberRepository.findById(memberId)).thenReturn(Optional.of(member));
        when(bookCopyRepository.findByBookIdAndStatusForUpdate(
                        eq(bookId), eq(BookStatus.AVAILABLE), any(Pageable.class)))
                .thenReturn(List.of(copy));
        when(book.getId()).thenReturn(bookId);
        when(copy.getStatus()).thenReturn(BookStatus.ISSUED);
        when(bookCopyRepository.findByBookIdOrderByIdAsc(bookId)).thenReturn(List.of(copy));
        when(member.getStatus()).thenReturn(MemberStatus.ACTIVE);
        when(member.getMembershipType()).thenReturn(MembershipType.FACULTY);
        when(bookIssueRepository.countByMemberIdAndIssueStatusIn(
                        eq(memberId), eq(List.of(IssueStatus.ISSUED, IssueStatus.OVERDUE))))
                .thenReturn(2L);
        when(bookIssueMapper.toEntity(
                        eq(book),
                        eq(copy),
                        eq(member),
                        any(LocalDate.class),
                        any(LocalDate.class),
                        eq(IssueStatus.ISSUED)))
                .thenReturn(bookIssue);
        when(bookIssueRepository.save(bookIssue)).thenReturn(bookIssue);
        when(bookIssueMapper.toResponse(
                        eq(bookIssue), eq(0L), eq(new BigDecimal("0.00")), isNull()))
                .thenReturn(response);

        bookIssueService.issueBook(request);

        LocalDate expectedToday = LocalDate.now(fixedClock);
        verify(bookIssueMapper)
                .toEntity(
                        eq(book),
                        eq(copy),
                        eq(member),
                        eq(expectedToday),
                        eq(expectedToday.plusDays(30)),
                        eq(IssueStatus.ISSUED));
    }

    @Test
    void shouldUseTierPolicyLoanDurationWhenIssuingBookToStaff() {
        Long bookId = 102L;
        Long memberId = 3L;
        BookIssueRequest request = new BookIssueRequest(bookId, memberId);

        Book book = mock(Book.class);
        BookCopy copy = mock(BookCopy.class);
        Member member = mock(Member.class);
        BookIssue bookIssue = mock(BookIssue.class);
        BookIssueResponse response = mock(BookIssueResponse.class);

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(book));
        when(memberRepository.findById(memberId)).thenReturn(Optional.of(member));
        when(bookCopyRepository.findByBookIdAndStatusForUpdate(
                        eq(bookId), eq(BookStatus.AVAILABLE), any(Pageable.class)))
                .thenReturn(List.of(copy));
        when(book.getId()).thenReturn(bookId);
        when(copy.getStatus()).thenReturn(BookStatus.ISSUED);
        when(bookCopyRepository.findByBookIdOrderByIdAsc(bookId)).thenReturn(List.of(copy));
        when(member.getStatus()).thenReturn(MemberStatus.ACTIVE);
        when(member.getMembershipType()).thenReturn(MembershipType.STAFF);
        when(bookIssueRepository.countByMemberIdAndIssueStatusIn(
                        eq(memberId), eq(List.of(IssueStatus.ISSUED, IssueStatus.OVERDUE))))
                .thenReturn(4L);
        when(bookIssueMapper.toEntity(
                        eq(book),
                        eq(copy),
                        eq(member),
                        any(LocalDate.class),
                        any(LocalDate.class),
                        eq(IssueStatus.ISSUED)))
                .thenReturn(bookIssue);
        when(bookIssueRepository.save(bookIssue)).thenReturn(bookIssue);
        when(bookIssueMapper.toResponse(
                        eq(bookIssue), eq(0L), eq(new BigDecimal("0.00")), isNull()))
                .thenReturn(response);

        bookIssueService.issueBook(request);

        LocalDate expectedToday = LocalDate.now(fixedClock);
        verify(bookIssueMapper)
                .toEntity(
                        eq(book),
                        eq(copy),
                        eq(member),
                        eq(expectedToday),
                        eq(expectedToday.plusDays(21)),
                        eq(IssueStatus.ISSUED));
    }

    @Test
    void shouldThrowMemberNotActiveExceptionWhenIssuingToSuspendedMember() {
        BookIssueRequest request = new BookIssueRequest(101L, 1L);
        Book book = mock(Book.class);
        BookCopy copy = mock(BookCopy.class);
        Member member = mock(Member.class);

        when(bookRepository.findById(101L)).thenReturn(Optional.of(book));
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
        when(bookCopyRepository.findByBookIdAndStatusForUpdate(
                        eq(101L), eq(BookStatus.AVAILABLE), any(Pageable.class)))
                .thenReturn(List.of(copy));
        when(member.getStatus()).thenReturn(MemberStatus.SUSPENDED);

        assertThrows(MemberNotActiveException.class, () -> bookIssueService.issueBook(request));
        verifyNoInteractions(bookIssueRepository, bookIssueMapper);
    }

    @Test
    void shouldThrowMemberNotActiveExceptionWhenIssuingToInactiveMember() {
        BookIssueRequest request = new BookIssueRequest(101L, 1L);
        Book book = mock(Book.class);
        BookCopy copy = mock(BookCopy.class);
        Member member = mock(Member.class);

        when(bookRepository.findById(101L)).thenReturn(Optional.of(book));
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
        when(bookCopyRepository.findByBookIdAndStatusForUpdate(
                        eq(101L), eq(BookStatus.AVAILABLE), any(Pageable.class)))
                .thenReturn(List.of(copy));
        when(member.getStatus()).thenReturn(MemberStatus.INACTIVE);

        assertThrows(MemberNotActiveException.class, () -> bookIssueService.issueBook(request));
        verifyNoInteractions(bookIssueRepository, bookIssueMapper);
    }

    @Test
    void shouldThrowBorrowingLimitExceededExceptionWhenMemberAtMaxActiveLoans() {
        BookIssueRequest request = new BookIssueRequest(101L, 1L);
        Book book = mock(Book.class);
        BookCopy copy = mock(BookCopy.class);
        Member member = mock(Member.class);

        when(bookRepository.findById(101L)).thenReturn(Optional.of(book));
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
        when(bookCopyRepository.findByBookIdAndStatusForUpdate(
                        eq(101L), eq(BookStatus.AVAILABLE), any(Pageable.class)))
                .thenReturn(List.of(copy));
        when(member.getStatus()).thenReturn(MemberStatus.ACTIVE);
        when(member.getMembershipType()).thenReturn(MembershipType.STUDENT);
        when(bookIssueRepository.countByMemberIdAndIssueStatusIn(
                        eq(1L), eq(List.of(IssueStatus.ISSUED, IssueStatus.OVERDUE))))
                .thenReturn(3L);

        assertThrows(
                BorrowingLimitExceededException.class, () -> bookIssueService.issueBook(request));
        verify(copy, never()).setStatus(BookStatus.ISSUED);
        verify(bookIssueRepository, never()).save(any());
    }

    @Test
    void shouldThrowBorrowingLimitExceededExceptionWhenStaffAtMaxActiveLoans() {
        BookIssueRequest request = new BookIssueRequest(101L, 3L);
        Book book = mock(Book.class);
        BookCopy copy = mock(BookCopy.class);
        Member member = mock(Member.class);

        when(bookRepository.findById(101L)).thenReturn(Optional.of(book));
        when(memberRepository.findById(3L)).thenReturn(Optional.of(member));
        when(bookCopyRepository.findByBookIdAndStatusForUpdate(
                        eq(101L), eq(BookStatus.AVAILABLE), any(Pageable.class)))
                .thenReturn(List.of(copy));
        when(member.getStatus()).thenReturn(MemberStatus.ACTIVE);
        when(member.getMembershipType()).thenReturn(MembershipType.STAFF);
        when(bookIssueRepository.countByMemberIdAndIssueStatusIn(
                        eq(3L), eq(List.of(IssueStatus.ISSUED, IssueStatus.OVERDUE))))
                .thenReturn(5L);

        assertThrows(
                BorrowingLimitExceededException.class, () -> bookIssueService.issueBook(request));
        verify(copy, never()).setStatus(BookStatus.ISSUED);
        verify(bookIssueRepository, never()).save(any());
    }

    @Test
    void shouldThrowBookCopyNotFoundWhenRequestedCopyDoesNotExist() {
        BookIssueRequest request = new BookIssueRequest(101L, 1L, 999L);

        when(bookRepository.findById(101L)).thenReturn(Optional.of(mock(Book.class)));
        when(memberRepository.findById(1L)).thenReturn(Optional.of(mock(Member.class)));
        when(bookCopyRepository.findByIdAndBookIdForUpdate(999L, 101L))
                .thenReturn(Optional.empty());

        assertThrows(BookCopyNotFoundException.class, () -> bookIssueService.issueBook(request));
    }

    @Test
    void shouldRestoreOnlyReturnedCopyWhenAnotherCopyIsDamaged() {
        Long issueId = 10L;
        Long bookId = 101L;

        Book book = mock(Book.class);
        BookCopy issuedCopy = mock(BookCopy.class);
        BookCopy damagedCopy = mock(BookCopy.class);
        BookIssue bookIssue = mock(BookIssue.class);
        BookIssueResponse response = mock(BookIssueResponse.class);

        when(bookIssueRepository.findById(issueId)).thenReturn(Optional.of(bookIssue));
        when(bookIssue.getIssueStatus()).thenReturn(IssueStatus.ISSUED);
        when(bookIssue.getBook()).thenReturn(book);
        when(bookIssue.getBookCopy()).thenReturn(issuedCopy);
        when(book.getId()).thenReturn(bookId);
        when(issuedCopy.getStatus()).thenReturn(BookStatus.AVAILABLE);
        when(damagedCopy.getStatus()).thenReturn(BookStatus.DAMAGED);
        when(bookCopyRepository.findByBookIdOrderByIdAsc(bookId))
                .thenReturn(List.of(damagedCopy, issuedCopy));
        when(bookIssueRepository.save(bookIssue)).thenReturn(bookIssue);
        when(bookIssueMapper.toResponse(
                        eq(bookIssue), eq(0L), eq(new BigDecimal("0.00")), isNull()))
                .thenReturn(response);

        BookIssueResponse result = bookIssueService.returnBook(issueId);

        assertSame(response, result);
        verify(issuedCopy).setStatus(BookStatus.AVAILABLE);
        verify(bookCopyRepository).save(issuedCopy);
        verify(damagedCopy, never()).setStatus(any());
        verify(book).setStatus(BookStatus.AVAILABLE);
    }

    // ============================================================
    // RENEW BOOK TESTS
    // ============================================================

    @Test
    void shouldRenewBookSuccessfully() {
        Long issueId = 1L;
        LocalDate originalDueDate = LocalDate.now(fixedClock).plusDays(5);

        BookIssue bookIssue = mock(BookIssue.class);
        Member member = mock(Member.class);
        BookIssueResponse expectedResponse = mock(BookIssueResponse.class);

        when(bookIssueRepository.findById(issueId)).thenReturn(Optional.of(bookIssue));
        when(bookIssue.getIssueStatus()).thenReturn(IssueStatus.ISSUED);
        when(bookIssue.getDueDate()).thenReturn(originalDueDate);
        when(bookIssue.getMember()).thenReturn(member);
        when(member.getStatus()).thenReturn(MemberStatus.ACTIVE);
        when(member.getMembershipType()).thenReturn(MembershipType.STUDENT);
        when(bookIssue.getRenewalCount()).thenReturn(0);
        when(bookIssueRepository.save(bookIssue)).thenReturn(bookIssue);
        when(bookIssueMapper.toResponse(bookIssue)).thenReturn(expectedResponse);

        BookIssueResponse result = bookIssueService.renewBook(issueId);

        assertSame(expectedResponse, result);
        verify(bookIssue).setDueDate(originalDueDate.plusDays(7));
        verify(bookIssue).setRenewalCount(1);
        verify(bookIssueRepository).save(bookIssue);
    }

    @Test
    void shouldRenewFacultyBookUsingFacultyRenewalDuration() {
        Long issueId = 2L;
        LocalDate originalDueDate = LocalDate.now(fixedClock).plusDays(10);

        BookIssue bookIssue = mock(BookIssue.class);
        Member member = mock(Member.class);
        BookIssueResponse expectedResponse = mock(BookIssueResponse.class);

        when(bookIssueRepository.findById(issueId)).thenReturn(Optional.of(bookIssue));
        when(bookIssue.getIssueStatus()).thenReturn(IssueStatus.ISSUED);
        when(bookIssue.getDueDate()).thenReturn(originalDueDate);
        when(bookIssue.getMember()).thenReturn(member);
        when(member.getStatus()).thenReturn(MemberStatus.ACTIVE);
        when(member.getMembershipType()).thenReturn(MembershipType.FACULTY);
        when(bookIssue.getRenewalCount()).thenReturn(2);
        when(bookIssueRepository.save(bookIssue)).thenReturn(bookIssue);
        when(bookIssueMapper.toResponse(bookIssue)).thenReturn(expectedResponse);

        BookIssueResponse result = bookIssueService.renewBook(issueId);

        assertSame(expectedResponse, result);
        verify(bookIssue).setDueDate(originalDueDate.plusDays(14));
        verify(bookIssue).setRenewalCount(3);
        verify(bookIssueRepository).save(bookIssue);
    }

    @Test
    void shouldThrowBookIssueNotFoundWhenRenewingNonExistentIssue() {
        when(bookIssueRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(BookIssueNotFoundException.class, () -> bookIssueService.renewBook(999L));
    }

    @Test
    void shouldThrowRenewalNotAllowedWhenIssueIsReturned() {
        BookIssue bookIssue = mock(BookIssue.class);
        when(bookIssueRepository.findById(1L)).thenReturn(Optional.of(bookIssue));
        when(bookIssue.getIssueStatus()).thenReturn(IssueStatus.RETURNED);

        assertThrows(RenewalNotAllowedException.class, () -> bookIssueService.renewBook(1L));
        verify(bookIssueRepository, never()).save(any());
    }

    @Test
    void shouldThrowRenewalNotAllowedWhenIssueStatusIsOverdue() {
        BookIssue bookIssue = mock(BookIssue.class);
        when(bookIssueRepository.findById(1L)).thenReturn(Optional.of(bookIssue));
        when(bookIssue.getIssueStatus()).thenReturn(IssueStatus.OVERDUE);

        assertThrows(RenewalNotAllowedException.class, () -> bookIssueService.renewBook(1L));
        verify(bookIssueRepository, never()).save(any());
    }

    @Test
    void shouldThrowRenewalNotAllowedWhenIssueIsPastDueDate() {
        BookIssue bookIssue = mock(BookIssue.class);
        when(bookIssueRepository.findById(1L)).thenReturn(Optional.of(bookIssue));
        when(bookIssue.getIssueStatus()).thenReturn(IssueStatus.ISSUED);
        when(bookIssue.getDueDate()).thenReturn(LocalDate.now(fixedClock).minusDays(1));

        assertThrows(RenewalNotAllowedException.class, () -> bookIssueService.renewBook(1L));
        verify(bookIssueRepository, never()).save(any());
    }

    @Test
    void shouldThrowMemberNotActiveWhenRenewingForSuspendedMember() {
        BookIssue bookIssue = mock(BookIssue.class);
        Member member = mock(Member.class);

        when(bookIssueRepository.findById(1L)).thenReturn(Optional.of(bookIssue));
        when(bookIssue.getIssueStatus()).thenReturn(IssueStatus.ISSUED);
        when(bookIssue.getDueDate()).thenReturn(LocalDate.now(fixedClock).plusDays(3));
        when(bookIssue.getMember()).thenReturn(member);
        when(member.getId()).thenReturn(10L);
        when(member.getStatus()).thenReturn(MemberStatus.SUSPENDED);

        assertThrows(MemberNotActiveException.class, () -> bookIssueService.renewBook(1L));
        verify(bookIssueRepository, never()).save(any());
    }

    @Test
    void shouldThrowMemberNotActiveWhenRenewingForInactiveMember() {
        BookIssue bookIssue = mock(BookIssue.class);
        Member member = mock(Member.class);

        when(bookIssueRepository.findById(1L)).thenReturn(Optional.of(bookIssue));
        when(bookIssue.getIssueStatus()).thenReturn(IssueStatus.ISSUED);
        when(bookIssue.getDueDate()).thenReturn(LocalDate.now(fixedClock).plusDays(3));
        when(bookIssue.getMember()).thenReturn(member);
        when(member.getId()).thenReturn(11L);
        when(member.getStatus()).thenReturn(MemberStatus.INACTIVE);

        assertThrows(MemberNotActiveException.class, () -> bookIssueService.renewBook(1L));
        verify(bookIssueRepository, never()).save(any());
    }

    @Test
    void shouldThrowRenewalNotAllowedWhenMaxRenewalsReached() {
        BookIssue bookIssue = mock(BookIssue.class);
        Member member = mock(Member.class);

        when(bookIssueRepository.findById(1L)).thenReturn(Optional.of(bookIssue));
        when(bookIssue.getIssueStatus()).thenReturn(IssueStatus.ISSUED);
        when(bookIssue.getDueDate()).thenReturn(LocalDate.now(fixedClock).plusDays(3));
        when(bookIssue.getMember()).thenReturn(member);
        when(member.getStatus()).thenReturn(MemberStatus.ACTIVE);
        when(member.getMembershipType()).thenReturn(MembershipType.STUDENT);
        when(bookIssue.getRenewalCount()).thenReturn(2);

        assertThrows(RenewalNotAllowedException.class, () -> bookIssueService.renewBook(1L));
        verify(bookIssueRepository, never()).save(any());
    }

    @Test
    void shouldBlockIssueWhenUnpaidFineBalanceExceedsThreshold() {
        Long bookId = 101L;
        Long memberId = 1L;
        BookIssueRequest request = new BookIssueRequest(bookId, memberId);

        Book book = mock(Book.class);
        BookCopy copy = mock(BookCopy.class);
        Member member = mock(Member.class);

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(book));
        when(memberRepository.findById(memberId)).thenReturn(Optional.of(member));
        when(bookCopyRepository.findByBookIdAndStatusForUpdate(
                        eq(bookId), eq(BookStatus.AVAILABLE), any(Pageable.class)))
                .thenReturn(List.of(copy));
        when(member.getStatus()).thenReturn(MemberStatus.ACTIVE);
        when(fineRepository.sumUnpaidAmountByMemberId(memberId))
                .thenReturn(new BigDecimal("10.01"));

        CirculationBlockedException ex =
                assertThrows(
                        CirculationBlockedException.class,
                        () -> bookIssueService.issueBook(request));

        assertTrue(ex.getMessage().contains("10.01"));
        assertTrue(ex.getMessage().contains("10.00"));
        verify(bookIssueRepository, never()).save(any());
        verify(bookCopyRepository, never()).save(any());
    }

    @Test
    void shouldAllowIssueWhenUnpaidFineBalanceEqualsThreshold() {
        Long bookId = 101L;
        Long memberId = 1L;
        BookIssueRequest request = new BookIssueRequest(bookId, memberId);

        Book book = mock(Book.class);
        BookCopy copy = mock(BookCopy.class);
        Member member = mock(Member.class);
        BookIssue bookIssue = mock(BookIssue.class);
        BookIssueResponse response = mock(BookIssueResponse.class);

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(book));
        when(memberRepository.findById(memberId)).thenReturn(Optional.of(member));
        when(bookCopyRepository.findByBookIdAndStatusForUpdate(
                        eq(bookId), eq(BookStatus.AVAILABLE), any(Pageable.class)))
                .thenReturn(List.of(copy));
        when(member.getStatus()).thenReturn(MemberStatus.ACTIVE);
        when(fineRepository.sumUnpaidAmountByMemberId(memberId))
                .thenReturn(new BigDecimal("10.00"));
        when(bookIssueRepository.countOverdueByMemberId(memberId, LocalDate.now(fixedClock)))
                .thenReturn(0L);
        when(member.getMembershipType()).thenReturn(MembershipType.STUDENT);
        when(bookIssueRepository.countByMemberIdAndIssueStatusIn(
                        eq(memberId), eq(List.of(IssueStatus.ISSUED, IssueStatus.OVERDUE))))
                .thenReturn(0L);
        when(book.getId()).thenReturn(bookId);
        when(copy.getStatus()).thenReturn(BookStatus.ISSUED);
        when(bookCopyRepository.findByBookIdOrderByIdAsc(bookId)).thenReturn(List.of(copy));
        when(bookIssueMapper.toEntity(
                        eq(book),
                        eq(copy),
                        eq(member),
                        any(LocalDate.class),
                        any(LocalDate.class),
                        eq(IssueStatus.ISSUED)))
                .thenReturn(bookIssue);
        when(bookIssueRepository.save(bookIssue)).thenReturn(bookIssue);
        when(bookIssueMapper.toResponse(
                        eq(bookIssue), eq(0L), eq(new BigDecimal("0.00")), isNull()))
                .thenReturn(response);

        BookIssueResponse result = bookIssueService.issueBook(request);

        assertSame(response, result);
        verify(bookIssueRepository).save(bookIssue);
    }

    @Test
    void shouldBlockIssueWhenMemberHasActiveOverdueLoan() {
        Long bookId = 101L;
        Long memberId = 1L;
        BookIssueRequest request = new BookIssueRequest(bookId, memberId);

        Book book = mock(Book.class);
        BookCopy copy = mock(BookCopy.class);
        Member member = mock(Member.class);

        when(bookRepository.findById(bookId)).thenReturn(Optional.of(book));
        when(memberRepository.findById(memberId)).thenReturn(Optional.of(member));
        when(bookCopyRepository.findByBookIdAndStatusForUpdate(
                        eq(bookId), eq(BookStatus.AVAILABLE), any(Pageable.class)))
                .thenReturn(List.of(copy));
        when(member.getStatus()).thenReturn(MemberStatus.ACTIVE);
        when(fineRepository.sumUnpaidAmountByMemberId(memberId)).thenReturn(new BigDecimal("0.00"));
        when(bookIssueRepository.countOverdueByMemberId(memberId, LocalDate.now(fixedClock)))
                .thenReturn(2L);

        CirculationBlockedException ex =
                assertThrows(
                        CirculationBlockedException.class,
                        () -> bookIssueService.issueBook(request));

        assertTrue(ex.getMessage().contains("overdue"));
        verify(bookIssueRepository, never()).save(any());
    }

    @Test
    void shouldBlockRenewalWhenUnpaidFineBalanceExceedsThreshold() {
        BookIssue bookIssue = mock(BookIssue.class);
        Member member = mock(Member.class);

        when(bookIssueRepository.findById(1L)).thenReturn(Optional.of(bookIssue));
        when(bookIssue.getIssueStatus()).thenReturn(IssueStatus.ISSUED);
        when(bookIssue.getDueDate()).thenReturn(LocalDate.now(fixedClock).plusDays(3));
        when(bookIssue.getMember()).thenReturn(member);
        when(member.getId()).thenReturn(15L);
        when(member.getStatus()).thenReturn(MemberStatus.ACTIVE);
        when(fineRepository.sumUnpaidAmountByMemberId(15L)).thenReturn(new BigDecimal("12.50"));

        CirculationBlockedException ex =
                assertThrows(
                        CirculationBlockedException.class, () -> bookIssueService.renewBook(1L));

        assertTrue(ex.getMessage().contains("12.50"));
        verify(bookIssueRepository, never()).save(any());
    }

    @Test
    void shouldBlockRenewalWhenMemberHasAnotherOverdueLoan() {
        BookIssue bookIssue = mock(BookIssue.class);
        Member member = mock(Member.class);

        when(bookIssueRepository.findById(1L)).thenReturn(Optional.of(bookIssue));
        when(bookIssue.getIssueStatus()).thenReturn(IssueStatus.ISSUED);
        when(bookIssue.getDueDate()).thenReturn(LocalDate.now(fixedClock).plusDays(3));
        when(bookIssue.getMember()).thenReturn(member);
        when(member.getId()).thenReturn(15L);
        when(member.getStatus()).thenReturn(MemberStatus.ACTIVE);
        when(fineRepository.sumUnpaidAmountByMemberId(15L)).thenReturn(new BigDecimal("5.00"));
        when(bookIssueRepository.countOverdueByMemberId(15L, LocalDate.now(fixedClock)))
                .thenReturn(1L);

        CirculationBlockedException ex =
                assertThrows(
                        CirculationBlockedException.class, () -> bookIssueService.renewBook(1L));

        assertTrue(ex.getMessage().contains("overdue"));
        verify(bookIssueRepository, never()).save(any());
    }
}
