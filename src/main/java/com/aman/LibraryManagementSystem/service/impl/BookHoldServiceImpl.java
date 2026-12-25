package com.aman.LibraryManagementSystem.service.impl;

import com.aman.LibraryManagementSystem.dto.request.CreateHoldRequest;
import com.aman.LibraryManagementSystem.dto.response.BookHoldResponse;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.entity.BookHold;
import com.aman.LibraryManagementSystem.entity.CirculationPolicy;
import com.aman.LibraryManagementSystem.entity.Member;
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
import com.aman.LibraryManagementSystem.service.BookHoldService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookHoldServiceImpl implements BookHoldService {

    private static final List<HoldStatus> ACTIVE_HOLD_STATUSES =
            List.of(HoldStatus.QUEUED, HoldStatus.READY_FOR_PICKUP);
    private static final List<IssueStatus> ACTIVE_ISSUE_STATUSES =
            List.of(IssueStatus.ISSUED, IssueStatus.OVERDUE);

    private final BookHoldRepository bookHoldRepository;
    private final BookRepository bookRepository;
    private final BookCopyRepository bookCopyRepository;
    private final BookIssueRepository bookIssueRepository;
    private final MemberRepository memberRepository;
    private final CirculationPolicyRepository circulationPolicyRepository;
    private final BookHoldMapper bookHoldMapper;
    private final Clock clock;

    public BookHoldServiceImpl(
            BookHoldRepository bookHoldRepository,
            BookRepository bookRepository,
            BookCopyRepository bookCopyRepository,
            BookIssueRepository bookIssueRepository,
            MemberRepository memberRepository,
            CirculationPolicyRepository circulationPolicyRepository,
            BookHoldMapper bookHoldMapper,
            Clock clock) {
        this.bookHoldRepository = bookHoldRepository;
        this.bookRepository = bookRepository;
        this.bookCopyRepository = bookCopyRepository;
        this.bookIssueRepository = bookIssueRepository;
        this.memberRepository = memberRepository;
        this.circulationPolicyRepository = circulationPolicyRepository;
        this.bookHoldMapper = bookHoldMapper;
        this.clock = clock;
    }

    @Override
    @Transactional
    public BookHoldResponse createHold(CreateHoldRequest request) {
        Book book =
                bookRepository
                        .findById(request.getBookId())
                        .orElseThrow(() -> new BookNotFoundException(request.getBookId()));

        Member member =
                memberRepository
                        .findById(request.getMemberId())
                        .orElseThrow(() -> new MemberNotFoundException(request.getMemberId()));

        if (member.getStatus() != MemberStatus.ACTIVE) {
            throw new MemberNotActiveException(request.getMemberId(), member.getStatus());
        }

        if (bookCopyRepository.countByBookIdAndStatus(request.getBookId(), BookStatus.AVAILABLE)
                > 0) {
            throw new HoldNotAllowedException(
                    "Cannot place a hold on book with id : "
                            + request.getBookId()
                            + " because an available copy exists.");
        }

        if (bookIssueRepository.existsByBookIdAndMemberIdAndIssueStatusIn(
                request.getBookId(), request.getMemberId(), ACTIVE_ISSUE_STATUSES)) {
            throw new HoldNotAllowedException(
                    "Member with id : "
                            + request.getMemberId()
                            + " already has an active loan for book : "
                            + request.getBookId());
        }

        if (bookHoldRepository.existsByBookIdAndMemberIdAndStatusIn(
                request.getBookId(), request.getMemberId(), ACTIVE_HOLD_STATUSES)) {
            throw new DuplicateHoldException(
                    "Member with id : "
                            + request.getMemberId()
                            + " already has an active hold on book : "
                            + request.getBookId());
        }

        int maxActiveHolds = resolveMaxActiveHolds(member.getMembershipType());
        long activeHoldCount =
                bookHoldRepository.countByMemberIdAndStatusIn(
                        request.getMemberId(), ACTIVE_HOLD_STATUSES);
        if (activeHoldCount >= maxActiveHolds) {
            throw new HoldLimitExceededException(
                    "Member with id : "
                            + request.getMemberId()
                            + " has reached the maximum active hold limit of "
                            + maxActiveHolds);
        }

        BookHold hold = new BookHold(book, member, HoldStatus.QUEUED, now());
        BookHold savedHold = bookHoldRepository.save(hold);

        return toResponseWithQueuePosition(savedHold);
    }

    @Override
    @Transactional(readOnly = true)
    public BookHoldResponse getHoldById(Long holdId) {
        BookHold hold =
                bookHoldRepository
                        .findById(holdId)
                        .orElseThrow(() -> new BookHoldNotFoundException(holdId));
        return toResponseWithQueuePosition(hold);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookHoldResponse> getHolds(Long bookId, Long memberId, HoldStatus status) {
        if (bookId != null && !bookRepository.existsById(bookId)) {
            throw new BookNotFoundException(bookId);
        }
        if (memberId != null && !memberRepository.existsById(memberId)) {
            throw new MemberNotFoundException(memberId);
        }

        return bookHoldRepository.findFiltered(bookId, memberId, status).stream()
                .map(this::toResponseWithQueuePosition)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookHoldResponse> getHoldsByBook(Long bookId, HoldStatus status) {
        if (!bookRepository.existsById(bookId)) {
            throw new BookNotFoundException(bookId);
        }

        return bookHoldRepository.findFiltered(bookId, null, status).stream()
                .map(this::toResponseWithQueuePosition)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookHoldResponse> getHoldsByMember(Long memberId, HoldStatus status) {
        if (!memberRepository.existsById(memberId)) {
            throw new MemberNotFoundException(memberId);
        }

        return bookHoldRepository.findFiltered(null, memberId, status).stream()
                .map(this::toResponseWithQueuePosition)
                .toList();
    }

    @Override
    @Transactional
    public BookHoldResponse cancelHold(Long holdId) {
        BookHold hold =
                bookHoldRepository
                        .findByIdForUpdate(holdId)
                        .orElseThrow(() -> new BookHoldNotFoundException(holdId));

        if (!ACTIVE_HOLD_STATUSES.contains(hold.getStatus())) {
            throw new HoldNotAllowedException(
                    "Cannot cancel hold with id : "
                            + holdId
                            + " because its current status is : "
                            + hold.getStatus());
        }

        HoldStatus previousStatus = hold.getStatus();
        BookCopy assignedCopy = hold.getBookCopy();
        hold.setStatus(HoldStatus.CANCELLED);
        hold.setCancelledAt(now());
        BookHold savedHold = bookHoldRepository.save(hold);

        if (previousStatus == HoldStatus.READY_FOR_PICKUP && assignedCopy != null) {
            releaseOrPromoteReservedCopy(hold.getBook(), assignedCopy);
        }

        return bookHoldMapper.toResponse(savedHold, null);
    }

    @Override
    @Transactional
    public int expireOverdueHolds() {
        Instant now = now();
        List<BookHold> expiredHolds =
                bookHoldRepository.findExpiredReadyHoldsForUpdate(HoldStatus.READY_FOR_PICKUP, now);

        int expiredCount = 0;
        for (BookHold hold : expiredHolds) {
            if (hold.getStatus() != HoldStatus.READY_FOR_PICKUP) {
                continue;
            }
            hold.setStatus(HoldStatus.EXPIRED);
            bookHoldRepository.save(hold);
            expiredCount++;

            BookCopy assignedCopy = hold.getBookCopy();
            if (assignedCopy != null) {
                releaseOrPromoteReservedCopy(hold.getBook(), assignedCopy);
            }
        }

        return expiredCount;
    }

    @Override
    @Transactional
    public Optional<BookHold> trapNextHoldForCopy(BookCopy copy) {
        if (copy == null || copy.getBook() == null || copy.getBook().getId() == null) {
            return Optional.empty();
        }

        List<BookHold> queuedHolds =
                bookHoldRepository.findByBookIdAndStatusOrderByPlacedAtAscIdAscForUpdate(
                        copy.getBook().getId(), HoldStatus.QUEUED, PageRequest.of(0, 1));
        if (queuedHolds.isEmpty()) {
            return Optional.empty();
        }

        BookHold nextHold = queuedHolds.getFirst();
        Instant now = now();
        int pickupWindowDays =
                resolveHoldPickupWindowDays(nextHold.getMember().getMembershipType());

        nextHold.setBookCopy(copy);
        nextHold.setStatus(HoldStatus.READY_FOR_PICKUP);
        nextHold.setReadyAt(now);
        nextHold.setPickupExpiresAt(now.plus(Duration.ofDays(pickupWindowDays)));

        copy.setStatus(BookStatus.RESERVED);
        bookCopyRepository.save(copy);
        BookHold savedHold = bookHoldRepository.save(nextHold);

        return Optional.of(savedHold);
    }

    @Override
    @Transactional
    public Optional<BookHold> findReadyHoldForCopyAndMember(Long copyId, Long memberId) {
        Instant now = now();
        return bookHoldRepository
                .findByBookCopyIdAndMemberIdAndStatusForUpdate(
                        copyId, memberId, HoldStatus.READY_FOR_PICKUP)
                .filter(hold -> isWithinPickupWindow(hold, now));
    }

    @Override
    @Transactional
    public Optional<BookHold> findReadyHoldForBookAndMember(Long bookId, Long memberId) {
        Instant now = now();
        return bookHoldRepository
                .findByBookIdAndMemberIdAndStatusForUpdate(
                        bookId, memberId, HoldStatus.READY_FOR_PICKUP)
                .stream()
                .filter(hold -> hold.getBookCopy() != null && isWithinPickupWindow(hold, now))
                .findFirst();
    }

    @Override
    @Transactional
    public void fulfillHold(BookHold hold) {
        hold.setStatus(HoldStatus.FULFILLED);
        hold.setFulfilledAt(now());
        bookHoldRepository.save(hold);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasActiveHoldByOtherMember(Long bookId, Long memberId) {
        return bookHoldRepository.existsByBookIdAndMemberIdNotAndStatusIn(
                bookId, memberId, ACTIVE_HOLD_STATUSES);
    }

    private void releaseOrPromoteReservedCopy(Book book, BookCopy assignedCopy) {
        BookCopy lockedCopy =
                bookCopyRepository
                        .findByIdAndBookIdForUpdate(assignedCopy.getId(), book.getId())
                        .orElse(assignedCopy);

        if (lockedCopy.getStatus() != BookStatus.RESERVED) {
            return;
        }

        Optional<BookHold> promoted = trapNextHoldForCopy(lockedCopy);
        if (promoted.isEmpty()) {
            lockedCopy.setStatus(BookStatus.AVAILABLE);
            bookCopyRepository.save(lockedCopy);
        }

        List<BookCopy> allCopies = bookCopyRepository.findByBookIdOrderByIdAsc(book.getId());
        book.setStatus(Book.deriveStatus(allCopies, book.getStatus()));
        bookRepository.save(book);
    }

    private boolean isWithinPickupWindow(BookHold hold, Instant now) {
        return hold.getPickupExpiresAt() == null || !now.isAfter(hold.getPickupExpiresAt());
    }

    private BookHoldResponse toResponseWithQueuePosition(BookHold hold) {
        Integer queuePosition = null;
        if (hold.getStatus() == HoldStatus.QUEUED
                && hold.getBook() != null
                && hold.getBook().getId() != null
                && hold.getId() != null) {
            long ahead =
                    bookHoldRepository.countQueuedAhead(
                            hold.getBook().getId(),
                            HoldStatus.QUEUED,
                            hold.getPlacedAt(),
                            hold.getId());
            queuePosition = Math.toIntExact(ahead + 1);
        }
        return bookHoldMapper.toResponse(hold, queuePosition);
    }

    private int resolveMaxActiveHolds(MembershipType membershipType) {
        return circulationPolicyRepository
                .findById(membershipType)
                .map(CirculationPolicy::getMaxActiveHolds)
                .orElse(membershipType.getMaxActiveHolds());
    }

    private int resolveHoldPickupWindowDays(MembershipType membershipType) {
        return circulationPolicyRepository
                .findById(membershipType)
                .map(CirculationPolicy::getHoldPickupWindowDays)
                .orElse(membershipType.getHoldPickupWindowDays());
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
