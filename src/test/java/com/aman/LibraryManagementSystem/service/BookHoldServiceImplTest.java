package com.aman.LibraryManagementSystem.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.aman.LibraryManagementSystem.dto.request.CreateHoldRequest;
import com.aman.LibraryManagementSystem.dto.response.BookHoldResponse;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.entity.BookHold;
import com.aman.LibraryManagementSystem.entity.CirculationPolicy;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.enums.HoldStatus;
import com.aman.LibraryManagementSystem.enums.IssueStatus;
import com.aman.LibraryManagementSystem.enums.MemberStatus;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.exception.book.BookNotFoundException;
import com.aman.LibraryManagementSystem.exception.hold.BookHoldNotFoundException;
import com.aman.LibraryManagementSystem.exception.hold.DuplicateHoldException;
import com.aman.LibraryManagementSystem.exception.hold.HoldLimitExceededException;
import com.aman.LibraryManagementSystem.exception.hold.HoldNotAllowedException;
import com.aman.LibraryManagementSystem.exception.member.MemberNotActiveException;
import com.aman.LibraryManagementSystem.exception.member.MemberNotFoundException;
import com.aman.LibraryManagementSystem.mapper.BookHoldMapper;
import com.aman.LibraryManagementSystem.repository.BookCopyRepository;
import com.aman.LibraryManagementSystem.repository.BookHoldRepository;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import com.aman.LibraryManagementSystem.repository.CirculationPolicyRepository;
import com.aman.LibraryManagementSystem.repository.MemberRepository;
import com.aman.LibraryManagementSystem.service.impl.BookHoldServiceImpl;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class BookHoldServiceImplTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-08-20T12:00:00Z");

    @Mock private BookHoldRepository bookHoldRepository;
    @Mock private BookRepository bookRepository;
    @Mock private BookCopyRepository bookCopyRepository;
    @Mock private BookIssueRepository bookIssueRepository;
    @Mock private MemberRepository memberRepository;
    @Mock private CirculationPolicyRepository circulationPolicyRepository;

    private BookHoldMapper bookHoldMapper;
    private Clock fixedClock;
    private BookHoldServiceImpl bookHoldService;

    @BeforeEach
    void setUp() {
        bookHoldMapper = new BookHoldMapper();
        fixedClock = Clock.fixed(FIXED_NOW, ZoneId.of("UTC"));
        bookHoldService =
                new BookHoldServiceImpl(
                        bookHoldRepository,
                        bookRepository,
                        bookCopyRepository,
                        bookIssueRepository,
                        memberRepository,
                        circulationPolicyRepository,
                        bookHoldMapper,
                        fixedClock);
    }

    @Test
    void shouldCreateHoldInQueuedStatusWithQueuePosition() {
        Book book = createBook(10L, "Clean Code");
        Member member = createMember(1L, "Alice", MembershipType.STUDENT, MemberStatus.ACTIVE);

        when(bookRepository.findById(10L)).thenReturn(Optional.of(book));
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
        when(bookCopyRepository.countByBookIdAndStatus(10L, BookStatus.AVAILABLE)).thenReturn(0L);
        when(bookIssueRepository.existsByBookIdAndMemberIdAndIssueStatusIn(
                        eq(10L), eq(1L), eq(List.of(IssueStatus.ISSUED, IssueStatus.OVERDUE))))
                .thenReturn(false);
        when(bookHoldRepository.existsByBookIdAndMemberIdAndStatusIn(
                        eq(10L),
                        eq(1L),
                        eq(List.of(HoldStatus.QUEUED, HoldStatus.READY_FOR_PICKUP))))
                .thenReturn(false);
        when(circulationPolicyRepository.findById(MembershipType.STUDENT))
                .thenReturn(Optional.empty());
        when(bookHoldRepository.countByMemberIdAndStatusIn(
                        eq(1L), eq(List.of(HoldStatus.QUEUED, HoldStatus.READY_FOR_PICKUP))))
                .thenReturn(0L);
        when(bookHoldRepository.save(any(BookHold.class)))
                .thenAnswer(
                        invocation -> {
                            BookHold saved = invocation.getArgument(0);
                            ReflectionTestUtils.setField(saved, "id", 55L);
                            return saved;
                        });
        when(bookHoldRepository.countQueuedAhead(10L, HoldStatus.QUEUED, FIXED_NOW, 55L))
                .thenReturn(1L);

        BookHoldResponse response = bookHoldService.createHold(new CreateHoldRequest(10L, 1L));

        assertEquals(55L, response.getId());
        assertEquals(10L, response.getBookId());
        assertEquals(1L, response.getMemberId());
        assertEquals(HoldStatus.QUEUED, response.getStatus());
        assertEquals(2, response.getQueuePosition());
        assertEquals(FIXED_NOW, response.getPlacedAt());
    }

    @Test
    void shouldRejectHoldWhenAvailableCopyExists() {
        Book book = createBook(10L, "Clean Code");
        Member member = createMember(1L, "Alice", MembershipType.STUDENT, MemberStatus.ACTIVE);

        when(bookRepository.findById(10L)).thenReturn(Optional.of(book));
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
        when(bookCopyRepository.countByBookIdAndStatus(10L, BookStatus.AVAILABLE)).thenReturn(1L);

        assertThrows(
                HoldNotAllowedException.class,
                () -> bookHoldService.createHold(new CreateHoldRequest(10L, 1L)));
        verify(bookHoldRepository, never()).save(any());
    }

    @Test
    void shouldRejectHoldWhenMemberIsNotActive() {
        Book book = createBook(10L, "Clean Code");
        Member member = createMember(1L, "Alice", MembershipType.STUDENT, MemberStatus.SUSPENDED);

        when(bookRepository.findById(10L)).thenReturn(Optional.of(book));
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));

        assertThrows(
                MemberNotActiveException.class,
                () -> bookHoldService.createHold(new CreateHoldRequest(10L, 1L)));
        verify(bookHoldRepository, never()).save(any());
    }

    @Test
    void shouldRejectHoldWhenMemberAlreadyHasActiveLoanForBook() {
        Book book = createBook(10L, "Clean Code");
        Member member = createMember(1L, "Alice", MembershipType.STUDENT, MemberStatus.ACTIVE);

        when(bookRepository.findById(10L)).thenReturn(Optional.of(book));
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
        when(bookCopyRepository.countByBookIdAndStatus(10L, BookStatus.AVAILABLE)).thenReturn(0L);
        when(bookIssueRepository.existsByBookIdAndMemberIdAndIssueStatusIn(eq(10L), eq(1L), any()))
                .thenReturn(true);

        assertThrows(
                HoldNotAllowedException.class,
                () -> bookHoldService.createHold(new CreateHoldRequest(10L, 1L)));
        verify(bookHoldRepository, never()).save(any());
    }

    @Test
    void shouldRejectDuplicateActiveHoldForSameMemberAndBook() {
        Book book = createBook(10L, "Clean Code");
        Member member = createMember(1L, "Alice", MembershipType.STUDENT, MemberStatus.ACTIVE);

        when(bookRepository.findById(10L)).thenReturn(Optional.of(book));
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
        when(bookCopyRepository.countByBookIdAndStatus(10L, BookStatus.AVAILABLE)).thenReturn(0L);
        when(bookIssueRepository.existsByBookIdAndMemberIdAndIssueStatusIn(eq(10L), eq(1L), any()))
                .thenReturn(false);
        when(bookHoldRepository.existsByBookIdAndMemberIdAndStatusIn(eq(10L), eq(1L), any()))
                .thenReturn(true);

        assertThrows(
                DuplicateHoldException.class,
                () -> bookHoldService.createHold(new CreateHoldRequest(10L, 1L)));
        verify(bookHoldRepository, never()).save(any());
    }

    @Test
    void shouldRejectHoldWhenMemberExceedsPolicyMaxActiveHolds() {
        Book book = createBook(10L, "Clean Code");
        Member member = createMember(1L, "Alice", MembershipType.STUDENT, MemberStatus.ACTIVE);
        CirculationPolicy policy = new CirculationPolicy(MembershipType.STUDENT, 14, 3, 2, 7, 2, 3);

        when(bookRepository.findById(10L)).thenReturn(Optional.of(book));
        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));
        when(bookCopyRepository.countByBookIdAndStatus(10L, BookStatus.AVAILABLE)).thenReturn(0L);
        when(bookIssueRepository.existsByBookIdAndMemberIdAndIssueStatusIn(eq(10L), eq(1L), any()))
                .thenReturn(false);
        when(bookHoldRepository.existsByBookIdAndMemberIdAndStatusIn(eq(10L), eq(1L), any()))
                .thenReturn(false);
        when(circulationPolicyRepository.findById(MembershipType.STUDENT))
                .thenReturn(Optional.of(policy));
        when(bookHoldRepository.countByMemberIdAndStatusIn(eq(1L), any())).thenReturn(2L);

        assertThrows(
                HoldLimitExceededException.class,
                () -> bookHoldService.createHold(new CreateHoldRequest(10L, 1L)));
        verify(bookHoldRepository, never()).save(any());
    }

    @Test
    void shouldThrowNotFoundWhenBookOrMemberMissing() {
        when(bookRepository.findById(99L)).thenReturn(Optional.empty());
        assertThrows(
                BookNotFoundException.class,
                () -> bookHoldService.createHold(new CreateHoldRequest(99L, 1L)));

        Book book = createBook(10L, "Clean Code");
        when(bookRepository.findById(10L)).thenReturn(Optional.of(book));
        when(memberRepository.findById(88L)).thenReturn(Optional.empty());
        assertThrows(
                MemberNotFoundException.class,
                () -> bookHoldService.createHold(new CreateHoldRequest(10L, 88L)));
    }

    @Test
    void shouldTrapOldestQueuedHoldAndSetPickupExpirationFromPolicy() {
        Book book = createBook(10L, "Clean Code");
        BookCopy copy = createCopy(100L, book, "BC-001", BookStatus.ISSUED);
        Member member = createMember(2L, "Bob", MembershipType.FACULTY, MemberStatus.ACTIVE);
        BookHold queuedHold =
                createHold(200L, book, member, HoldStatus.QUEUED, FIXED_NOW.minusSeconds(60));
        CirculationPolicy facultyPolicy =
                new CirculationPolicy(MembershipType.FACULTY, 30, 10, 3, 14, 10, 5);

        when(bookHoldRepository.findByBookIdAndStatusOrderByPlacedAtAscIdAscForUpdate(
                        eq(10L), eq(HoldStatus.QUEUED), any(Pageable.class)))
                .thenReturn(List.of(queuedHold));
        when(circulationPolicyRepository.findById(MembershipType.FACULTY))
                .thenReturn(Optional.of(facultyPolicy));
        when(bookHoldRepository.save(queuedHold)).thenReturn(queuedHold);

        Optional<BookHold> result = bookHoldService.trapNextHoldForCopy(copy);

        assertTrue(result.isPresent());
        assertEquals(HoldStatus.READY_FOR_PICKUP, queuedHold.getStatus());
        assertSame(copy, queuedHold.getBookCopy());
        assertEquals(FIXED_NOW, queuedHold.getReadyAt());
        assertEquals(FIXED_NOW.plus(Duration.ofDays(5)), queuedHold.getPickupExpiresAt());
        assertEquals(BookStatus.RESERVED, copy.getStatus());
        verify(bookCopyRepository).save(copy);
    }

    @Test
    void shouldCancelReadyHoldAndPromoteNextQueuedPatron() {
        Book book = createBook(10L, "Clean Code");
        BookCopy copy = createCopy(100L, book, "BC-001", BookStatus.RESERVED);
        Member member1 = createMember(1L, "Alice", MembershipType.STUDENT, MemberStatus.ACTIVE);
        Member member2 = createMember(2L, "Bob", MembershipType.STUDENT, MemberStatus.ACTIVE);

        BookHold readyHold =
                createHold(
                        201L,
                        book,
                        member1,
                        HoldStatus.READY_FOR_PICKUP,
                        FIXED_NOW.minusSeconds(120));
        readyHold.setBookCopy(copy);
        BookHold nextQueued =
                createHold(202L, book, member2, HoldStatus.QUEUED, FIXED_NOW.minusSeconds(60));

        when(bookHoldRepository.findByIdForUpdate(201L)).thenReturn(Optional.of(readyHold));
        when(bookHoldRepository.save(any(BookHold.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookCopyRepository.findByIdAndBookIdForUpdate(100L, 10L))
                .thenReturn(Optional.of(copy));
        when(bookHoldRepository.findByBookIdAndStatusOrderByPlacedAtAscIdAscForUpdate(
                        eq(10L), eq(HoldStatus.QUEUED), any(Pageable.class)))
                .thenReturn(List.of(nextQueued));
        when(circulationPolicyRepository.findById(MembershipType.STUDENT))
                .thenReturn(Optional.empty());
        when(bookCopyRepository.findByBookIdOrderByIdAsc(10L)).thenReturn(List.of(copy));

        BookHoldResponse response = bookHoldService.cancelHold(201L);

        assertEquals(HoldStatus.CANCELLED, response.getStatus());
        assertEquals(FIXED_NOW, readyHold.getCancelledAt());
        assertEquals(HoldStatus.READY_FOR_PICKUP, nextQueued.getStatus());
        assertSame(copy, nextQueued.getBookCopy());
        assertEquals(BookStatus.RESERVED, copy.getStatus());
        assertEquals(BookStatus.RESERVED, book.getStatus());
    }

    @Test
    void shouldExpireOverdueReadyHoldAndReleaseCopyWhenQueueIsEmpty() {
        Book book = createBook(10L, "Clean Code");
        book.setStatus(BookStatus.RESERVED);
        BookCopy copy = createCopy(100L, book, "BC-001", BookStatus.RESERVED);
        Member member = createMember(1L, "Alice", MembershipType.STUDENT, MemberStatus.ACTIVE);

        BookHold expiredHold =
                createHold(
                        201L,
                        book,
                        member,
                        HoldStatus.READY_FOR_PICKUP,
                        FIXED_NOW.minus(Duration.ofDays(4)));
        expiredHold.setBookCopy(copy);
        expiredHold.setPickupExpiresAt(FIXED_NOW.minus(Duration.ofHours(1)));

        when(bookHoldRepository.findExpiredReadyHoldsForUpdate(
                        HoldStatus.READY_FOR_PICKUP, FIXED_NOW))
                .thenReturn(List.of(expiredHold));
        when(bookCopyRepository.findByIdAndBookIdForUpdate(100L, 10L))
                .thenReturn(Optional.of(copy));
        when(bookHoldRepository.findByBookIdAndStatusOrderByPlacedAtAscIdAscForUpdate(
                        eq(10L), eq(HoldStatus.QUEUED), any(Pageable.class)))
                .thenReturn(List.of());
        when(bookCopyRepository.findByBookIdOrderByIdAsc(10L)).thenReturn(List.of(copy));

        int expiredCount = bookHoldService.expireOverdueHolds();

        assertEquals(1, expiredCount);
        assertEquals(HoldStatus.EXPIRED, expiredHold.getStatus());
        assertEquals(BookStatus.AVAILABLE, copy.getStatus());
        assertEquals(BookStatus.AVAILABLE, book.getStatus());
        verify(bookCopyRepository).save(copy);
        verify(bookRepository).save(book);
    }

    @Test
    void shouldThrowNotFoundWhenCancellingMissingHold() {
        when(bookHoldRepository.findByIdForUpdate(999L)).thenReturn(Optional.empty());
        assertThrows(BookHoldNotFoundException.class, () -> bookHoldService.cancelHold(999L));
    }

    @Test
    void shouldReturnEmptyWhenReadyHoldPickupWindowHasExpired() {
        Book book = createBook(10L, "Clean Code");
        BookCopy copy = createCopy(100L, book, "BC-001", BookStatus.RESERVED);
        Member member = createMember(1L, "Alice", MembershipType.STUDENT, MemberStatus.ACTIVE);
        BookHold expiredHold =
                createHold(
                        201L,
                        book,
                        member,
                        HoldStatus.READY_FOR_PICKUP,
                        FIXED_NOW.minus(Duration.ofDays(4)));
        expiredHold.setBookCopy(copy);
        expiredHold.setPickupExpiresAt(FIXED_NOW.minusSeconds(1));

        when(bookHoldRepository.findByBookCopyIdAndMemberIdAndStatusForUpdate(
                        100L, 1L, HoldStatus.READY_FOR_PICKUP))
                .thenReturn(Optional.of(expiredHold));

        assertTrue(bookHoldService.findReadyHoldForCopyAndMember(100L, 1L).isEmpty());
    }

    private Book createBook(Long id, String title) {
        Book book = new Book(title, "Robert C. Martin", "9780132350884", BookCategory.PROGRAMMING);
        ReflectionTestUtils.setField(book, "id", id);
        return book;
    }

    private BookCopy createCopy(Long id, Book book, String barcode, BookStatus status) {
        BookCopy copy = new BookCopy(book, barcode, status);
        ReflectionTestUtils.setField(copy, "id", id);
        return copy;
    }

    private Member createMember(Long id, String name, MembershipType type, MemberStatus status) {
        Member member = new Member(name, name.toLowerCase() + "@example.com", "1234567890", type);
        member.setStatus(status);
        ReflectionTestUtils.setField(member, "id", id);
        return member;
    }

    private BookHold createHold(
            Long id, Book book, Member member, HoldStatus status, Instant placedAt) {
        BookHold hold = new BookHold(book, member, status, placedAt);
        ReflectionTestUtils.setField(hold, "id", id);
        return hold;
    }
}
