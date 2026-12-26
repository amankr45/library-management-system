package com.aman.LibraryManagementSystem.service.impl;

import com.aman.LibraryManagementSystem.dto.request.BarcodeCheckInRequest;
import com.aman.LibraryManagementSystem.dto.request.BarcodeCheckOutRequest;
import com.aman.LibraryManagementSystem.dto.request.BookIssueRequest;
import com.aman.LibraryManagementSystem.dto.response.BookIssuePageResponse;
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
import com.aman.LibraryManagementSystem.exception.issue.RenewalNotAllowedException;
import com.aman.LibraryManagementSystem.exception.member.MemberNotActiveException;
import com.aman.LibraryManagementSystem.exception.member.MemberNotFoundException;
import com.aman.LibraryManagementSystem.mapper.BookIssueMapper;
import com.aman.LibraryManagementSystem.repository.BookCopyRepository;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import com.aman.LibraryManagementSystem.repository.FineRepository;
import com.aman.LibraryManagementSystem.repository.MemberRepository;
import com.aman.LibraryManagementSystem.repository.specification.BookIssueSpecifications;
import com.aman.LibraryManagementSystem.service.BookIssueService;
import com.aman.LibraryManagementSystem.service.FineCalculator;
import com.aman.LibraryManagementSystem.util.CursorCodec;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookIssueServiceImpl implements BookIssueService {

    private static final List<IssueStatus> ACTIVE_ISSUE_STATUSES =
            List.of(IssueStatus.ISSUED, IssueStatus.OVERDUE);
    private static final BigDecimal ZERO_AMOUNT = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final BookIssueRepository bookIssueRepository;
    private final BookRepository bookRepository;
    private final BookCopyRepository bookCopyRepository;
    private final MemberRepository memberRepository;
    private final FineRepository fineRepository;
    private final BookIssueMapper bookIssueMapper;
    private final FineCalculator fineCalculator;
    private final Clock clock;

    public BookIssueServiceImpl(
            BookIssueRepository bookIssueRepository,
            BookRepository bookRepository,
            BookCopyRepository bookCopyRepository,
            MemberRepository memberRepository,
            FineRepository fineRepository,
            BookIssueMapper bookIssueMapper,
            FineCalculator fineCalculator,
            Clock clock) {
        this.bookIssueRepository = bookIssueRepository;
        this.bookRepository = bookRepository;
        this.bookCopyRepository = bookCopyRepository;
        this.memberRepository = memberRepository;
        this.fineRepository = fineRepository;
        this.bookIssueMapper = bookIssueMapper;
        this.fineCalculator = fineCalculator;
        this.clock = clock;
    }

    @Override
    @Transactional
    public BookIssueResponse issueBook(BookIssueRequest request) {
        Book book =
                bookRepository
                        .findById(request.getBookId())
                        .orElseThrow(() -> new BookNotFoundException(request.getBookId()));

        Member member =
                memberRepository
                        .findById(request.getMemberId())
                        .orElseThrow(() -> new MemberNotFoundException(request.getMemberId()));

        BookCopy selectedCopy;
        if (request.getCopyId() != null) {
            selectedCopy =
                    bookCopyRepository
                            .findByIdAndBookIdForUpdate(request.getCopyId(), request.getBookId())
                            .orElseThrow(
                                    () ->
                                            new BookCopyNotFoundException(
                                                    request.getBookId(), request.getCopyId()));

            if (selectedCopy.getStatus() != BookStatus.AVAILABLE) {
                throw new BookAlreadyIssuedException(
                        "Book copy cannot be issued because its current status is : "
                                + selectedCopy.getStatus());
            }
        } else {
            List<BookCopy> availableCopies =
                    bookCopyRepository.findByBookIdAndStatusForUpdate(
                            request.getBookId(), BookStatus.AVAILABLE, PageRequest.of(0, 1));
            if (availableCopies.isEmpty()) {
                throw new BookAlreadyIssuedException(
                        "No available copies to issue for book : " + request.getBookId());
            }
            selectedCopy = availableCopies.getFirst();
        }

        return completeCheckout(book, selectedCopy, member, request.getMemberId());
    }

    @Override
    @Transactional
    public BookIssueResponse checkOutByBarcode(BarcodeCheckOutRequest request) {
        String barcode =
                request != null && request.getItemBarcode() != null
                        ? request.getItemBarcode().trim()
                        : null;
        if (barcode == null || barcode.isEmpty()) {
            throw new IllegalArgumentException("Item barcode is required");
        }

        Long memberId = request.getMemberId();
        String memberEmail =
                request.getMemberEmail() != null ? request.getMemberEmail().trim() : null;
        if (memberEmail != null && memberEmail.isEmpty()) {
            memberEmail = null;
        }

        if (memberId == null && memberEmail == null) {
            throw new IllegalArgumentException("Either memberId or memberEmail is required");
        }

        BookCopy selectedCopy =
                bookCopyRepository
                        .findByBarcodeForUpdate(barcode)
                        .orElseThrow(() -> new BookCopyNotFoundException(barcode));

        if (selectedCopy.getStatus() != BookStatus.AVAILABLE) {
            throw new BookAlreadyIssuedException(
                    "Book copy with barcode '"
                            + barcode
                            + "' cannot be issued because its current status is : "
                            + selectedCopy.getStatus());
        }

        Member member = resolveMemberForCheckout(memberId, memberEmail);

        return completeCheckout(selectedCopy.getBook(), selectedCopy, member, member.getId());
    }

    @Override
    @Transactional
    public BookIssueResponse returnBook(Long issueId) {
        BookIssue bookIssue =
                bookIssueRepository
                        .findById(issueId)
                        .orElseThrow(() -> new BookIssueNotFoundException(issueId));

        if (bookIssue.getIssueStatus() == IssueStatus.RETURNED) {
            throw new BookAlreadyReturnedException(
                    "Book issue has already been returned with id : " + issueId);
        }

        return completeReturn(bookIssue);
    }

    @Override
    @Transactional
    public BookIssueResponse checkInByBarcode(BarcodeCheckInRequest request) {
        String barcode =
                request != null && request.getItemBarcode() != null
                        ? request.getItemBarcode().trim()
                        : null;
        if (barcode == null || barcode.isEmpty()) {
            throw new IllegalArgumentException("Item barcode is required");
        }

        BookIssue activeIssue =
                bookIssueRepository
                        .findFirstByBookCopyBarcodeAndIssueStatusInOrderByIssueDateDescIdDesc(
                                barcode, ACTIVE_ISSUE_STATUSES)
                        .orElseThrow(
                                () -> {
                                    Optional<BookCopy> copy =
                                            bookCopyRepository.findByBarcode(barcode);
                                    if (copy.isEmpty()) {
                                        return new BookCopyNotFoundException(barcode);
                                    }
                                    return new BookIssueNotFoundException(
                                            "No active book issue found for barcode '"
                                                    + barcode
                                                    + "' (current copy status: "
                                                    + copy.get().getStatus()
                                                    + ")");
                                });

        return completeReturn(activeIssue);
    }

    private Member resolveMemberForCheckout(Long memberId, String memberEmail) {
        if (memberId != null && memberEmail != null) {
            Optional<Member> byId = memberRepository.findById(memberId);
            Optional<Member> byEmail = memberRepository.findByEmailIgnoreCase(memberEmail);

            if (byId.isEmpty() && byEmail.isEmpty()) {
                throw new MemberNotFoundException(memberId);
            }
            if (byId.isEmpty()
                    || byEmail.isEmpty()
                    || !Objects.equals(byId.get().getId(), byEmail.get().getId())) {
                throw new IllegalArgumentException(
                        "Provided memberId ("
                                + memberId
                                + ") and memberEmail ("
                                + memberEmail
                                + ") do not refer to the same member");
            }
            return byId.get();
        }

        if (memberId != null) {
            return memberRepository
                    .findById(memberId)
                    .orElseThrow(() -> new MemberNotFoundException(memberId));
        }

        return memberRepository
                .findByEmailIgnoreCase(memberEmail)
                .orElseThrow(() -> new MemberNotFoundException(memberEmail));
    }

    private BookIssueResponse completeCheckout(
            Book book, BookCopy selectedCopy, Member member, Long memberId) {
        if (member.getStatus() != MemberStatus.ACTIVE) {
            throw new MemberNotActiveException(memberId, member.getStatus());
        }

        MembershipType membershipType = member.getMembershipType();

        long activeLoanCount =
                bookIssueRepository.countByMemberIdAndIssueStatusIn(
                        memberId, ACTIVE_ISSUE_STATUSES);

        if (activeLoanCount >= membershipType.getMaxActiveLoans()) {
            throw new BorrowingLimitExceededException(
                    "Member with id : "
                            + memberId
                            + " has reached the maximum active loan limit of "
                            + membershipType.getMaxActiveLoans());
        }

        LocalDate issueDate = LocalDate.now(clock);
        LocalDate dueDate = issueDate.plusDays(membershipType.getLoanDurationDays());

        BookIssue bookIssue =
                bookIssueMapper.toEntity(
                        book, selectedCopy, member, issueDate, dueDate, IssueStatus.ISSUED);

        selectedCopy.setStatus(BookStatus.ISSUED);
        bookCopyRepository.save(selectedCopy);

        syncBookDerivedStatus(book);

        BookIssue savedBookIssue = bookIssueRepository.save(bookIssue);

        return bookIssueMapper.toResponse(savedBookIssue, 0L, ZERO_AMOUNT, null);
    }

    private BookIssueResponse completeReturn(BookIssue bookIssue) {
        LocalDate returnDate = LocalDate.now(clock);
        FineCalculator.FineCalculationResult calculation =
                fineCalculator.calculate(bookIssue.getDueDate(), returnDate);

        bookIssue.setReturnDate(returnDate);
        bookIssue.setIssueStatus(IssueStatus.RETURNED);
        bookIssue.setOverdueDays(Math.toIntExact(calculation.overdueDays()));
        bookIssue.setFineAmount(calculation.fineAmount());
        if (calculation.fineAmount().compareTo(BigDecimal.ZERO) > 0) {
            bookIssue.setFinePaid(false);
        }

        Book book = bookIssue.getBook();
        BookCopy bookCopy = bookIssue.getBookCopy();
        if (bookCopy != null) {
            bookCopy.setStatus(BookStatus.AVAILABLE);
            bookCopyRepository.save(bookCopy);
            syncBookDerivedStatus(book);
        } else {
            book.setStatus(BookStatus.AVAILABLE);
        }

        BookIssue savedBookIssue = bookIssueRepository.save(bookIssue);

        FineStatus fineStatus = null;
        if (calculation.fineAmount().compareTo(BigDecimal.ZERO) > 0) {
            Fine existingFine =
                    savedBookIssue.getId() != null
                            ? fineRepository.findByBookIssueId(savedBookIssue.getId()).orElse(null)
                            : null;

            if (existingFine != null) {
                fineStatus = existingFine.getStatus();
            } else {
                Fine fine =
                        new Fine(
                                savedBookIssue,
                                savedBookIssue.getMember(),
                                calculation.overdueDays(),
                                calculation.fineAmount(),
                                FineStatus.UNPAID,
                                returnDate);
                Fine savedFine = fineRepository.save(fine);
                fineStatus = savedFine != null ? savedFine.getStatus() : FineStatus.UNPAID;
            }
        }

        return bookIssueMapper.toResponse(
                savedBookIssue, calculation.overdueDays(), calculation.fineAmount(), fineStatus);
    }

    private void syncBookDerivedStatus(Book book) {
        List<BookCopy> copies = bookCopyRepository.findByBookIdOrderByIdAsc(book.getId());
        book.setStatus(Book.deriveStatus(copies, book.getStatus()));
    }

    @Override
    @Transactional
    public BookIssueResponse renewBook(Long issueId) {
        BookIssue bookIssue =
                bookIssueRepository
                        .findById(issueId)
                        .orElseThrow(() -> new BookIssueNotFoundException(issueId));

        if (bookIssue.getIssueStatus() == IssueStatus.RETURNED) {
            throw new RenewalNotAllowedException(
                    "Cannot renew book issue with id : "
                            + issueId
                            + " because it has already been returned.");
        }

        if (bookIssue.getIssueStatus() == IssueStatus.OVERDUE
                || bookIssue.getIssueStatus() != IssueStatus.ISSUED) {
            throw new RenewalNotAllowedException(
                    "Cannot renew book issue with id : "
                            + issueId
                            + " because its current status is : "
                            + bookIssue.getIssueStatus());
        }

        LocalDate today = LocalDate.now(clock);
        if (bookIssue.getDueDate() != null && bookIssue.getDueDate().isBefore(today)) {
            throw new RenewalNotAllowedException(
                    "Cannot renew book issue with id : "
                            + issueId
                            + " because it is past its due date.");
        }

        Member member = bookIssue.getMember();
        if (member.getStatus() != MemberStatus.ACTIVE) {
            throw new MemberNotActiveException(member.getId(), member.getStatus());
        }

        MembershipType membershipType = member.getMembershipType();

        if (bookIssue.getRenewalCount() >= membershipType.getMaxRenewals()) {
            throw new RenewalNotAllowedException(
                    "Cannot renew book issue with id : "
                            + issueId
                            + " because the maximum renewal limit of "
                            + membershipType.getMaxRenewals()
                            + " has been reached.");
        }

        bookIssue.setDueDate(
                bookIssue.getDueDate().plusDays(membershipType.getRenewalDurationDays()));
        bookIssue.setRenewalCount(bookIssue.getRenewalCount() + 1);

        BookIssue savedBookIssue = bookIssueRepository.save(bookIssue);

        return bookIssueMapper.toResponse(savedBookIssue);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BookIssueResponse> getAllBookIssues(Pageable pageable) {
        Page<BookIssue> bookIssues = bookIssueRepository.findAll(pageable);
        return toPageResponse(bookIssues);
    }

    @Override
    @Transactional(readOnly = true)
    public CursorPageResponse<BookIssueResponse> getAllBookIssues(String cursor, Integer limit) {
        int effectiveLimit = CursorCodec.resolveLimit(limit);
        CursorCodec.BookIssueCursor decodedCursor =
                cursor == null ? null : CursorCodec.decodeBookIssueCursor(cursor);

        Pageable fetchLimit = PageRequest.of(0, effectiveLimit + 1);
        List<BookIssue> fetched =
                decodedCursor == null
                        ? bookIssueRepository.findFirstPage(fetchLimit)
                        : bookIssueRepository.findNextPage(
                                decodedCursor.issueDate(), decodedCursor.id(), fetchLimit);

        return buildCursorPageResponse(fetched, effectiveLimit);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BookIssueResponse> getBookIssues(
            IssueStatus status,
            Long memberId,
            Long bookId,
            Boolean overdueOnly,
            Pageable pageable) {
        LocalDate today = LocalDate.now(clock);
        Specification<BookIssue> specification =
                Specification.allOf(
                        BookIssueSpecifications.hasStatus(status),
                        BookIssueSpecifications.hasMemberId(memberId),
                        BookIssueSpecifications.hasBookId(bookId),
                        BookIssueSpecifications.isOverdueOnly(overdueOnly, today));
        Page<BookIssue> bookIssues = bookIssueRepository.findAll(specification, pageable);
        return toPageResponse(bookIssues);
    }

    @Override
    @Transactional(readOnly = true)
    public BookIssuePageResponse getOverdueBookIssues(Pageable pageable) {
        LocalDate today = LocalDate.now(clock);
        Pageable effectivePageable =
                pageable.getSort().isSorted()
                        ? pageable
                        : PageRequest.of(
                                pageable.getPageNumber(),
                                pageable.getPageSize(),
                                Sort.by(Sort.Direction.ASC, "dueDate"));

        Specification<BookIssue> specification =
                Specification.allOf(
                        BookIssueSpecifications.hasStatus(null),
                        BookIssueSpecifications.hasMemberId(null),
                        BookIssueSpecifications.hasBookId(null),
                        BookIssueSpecifications.isOverdueOnly(Boolean.TRUE, today));

        Page<BookIssue> overduePage = bookIssueRepository.findAll(specification, effectivePageable);

        List<BookIssueResponse> content = mapIssuesWithFineDetails(overduePage.getContent(), today);

        return new BookIssuePageResponse(
                content,
                overduePage.getNumber(),
                overduePage.getSize(),
                overduePage.getTotalElements(),
                overduePage.getTotalPages(),
                overduePage.isFirst(),
                overduePage.isLast());
    }

    @Override
    @Transactional(readOnly = true)
    public BookIssueResponse getBookIssueById(Long issueId) {

        BookIssue bookIssue =
                bookIssueRepository
                        .findById(issueId)
                        .orElseThrow(() -> new BookIssueNotFoundException(issueId));

        LocalDate today = LocalDate.now(clock);
        Fine fine =
                (bookIssue.getIssueStatus() == IssueStatus.RETURNED && bookIssue.getId() != null)
                        ? fineRepository.findByBookIssueId(bookIssue.getId()).orElse(null)
                        : null;

        return mapSingleIssue(bookIssue, fine, today);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BookIssueResponse> getBookIssueHistoryByMember(
            Long memberId, Pageable pageable) {
        memberRepository
                .findById(memberId)
                .orElseThrow(() -> new MemberNotFoundException(memberId));

        Page<BookIssue> bookIssues =
                bookIssueRepository.findByMemberIdOrderByIssueDateDesc(memberId, pageable);

        return toPageResponse(bookIssues);
    }

    @Override
    @Transactional(readOnly = true)
    public CursorPageResponse<BookIssueResponse> getBookIssueHistoryByMember(
            Long memberId, String cursor, Integer limit) {
        int effectiveLimit = CursorCodec.resolveLimit(limit);
        CursorCodec.BookIssueCursor decodedCursor =
                cursor == null ? null : CursorCodec.decodeBookIssueCursor(cursor);

        memberRepository
                .findById(memberId)
                .orElseThrow(() -> new MemberNotFoundException(memberId));

        Pageable fetchLimit = PageRequest.of(0, effectiveLimit + 1);
        List<BookIssue> fetched =
                decodedCursor == null
                        ? bookIssueRepository.findMemberHistoryFirstPage(memberId, fetchLimit)
                        : bookIssueRepository.findMemberHistoryNextPage(
                                memberId,
                                decodedCursor.issueDate(),
                                decodedCursor.id(),
                                fetchLimit);

        return buildCursorPageResponse(fetched, effectiveLimit);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BookIssueResponse> getBookIssueHistoryByBook(
            Long bookId, Pageable pageable) {
        bookRepository.findById(bookId).orElseThrow(() -> new BookNotFoundException(bookId));

        Page<BookIssue> bookIssues =
                bookIssueRepository.findByBookIdOrderByIssueDateDesc(bookId, pageable);

        return toPageResponse(bookIssues);
    }

    @Override
    @Transactional(readOnly = true)
    public CursorPageResponse<BookIssueResponse> getBookIssueHistoryByBook(
            Long bookId, String cursor, Integer limit) {
        int effectiveLimit = CursorCodec.resolveLimit(limit);
        CursorCodec.BookIssueCursor decodedCursor =
                cursor == null ? null : CursorCodec.decodeBookIssueCursor(cursor);

        bookRepository.findById(bookId).orElseThrow(() -> new BookNotFoundException(bookId));

        Pageable fetchLimit = PageRequest.of(0, effectiveLimit + 1);
        List<BookIssue> fetched =
                decodedCursor == null
                        ? bookIssueRepository.findBookHistoryFirstPage(bookId, fetchLimit)
                        : bookIssueRepository.findBookHistoryNextPage(
                                bookId, decodedCursor.issueDate(), decodedCursor.id(), fetchLimit);

        return buildCursorPageResponse(fetched, effectiveLimit);
    }

    private PageResponse<BookIssueResponse> toPageResponse(Page<BookIssue> page) {
        List<BookIssueResponse> content =
                mapIssuesWithFineDetails(page.getContent(), LocalDate.now(clock));
        return new PageResponse<>(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast());
    }

    private CursorPageResponse<BookIssueResponse> buildCursorPageResponse(
            List<BookIssue> fetched, int limit) {
        boolean hasNext = fetched.size() > limit;
        List<BookIssue> pageItems = hasNext ? fetched.subList(0, limit) : fetched;
        List<BookIssueResponse> content = mapIssuesWithFineDetails(pageItems, LocalDate.now(clock));

        String nextCursor = null;
        if (hasNext && !pageItems.isEmpty()) {
            BookIssue lastItem = pageItems.get(pageItems.size() - 1);
            nextCursor =
                    CursorCodec.encodeBookIssueCursor(lastItem.getIssueDate(), lastItem.getId());
        }

        return new CursorPageResponse<>(content, content.size(), hasNext, nextCursor);
    }

    private List<BookIssueResponse> mapIssuesWithFineDetails(
            List<BookIssue> issues, LocalDate today) {
        if (issues.isEmpty()) {
            return List.of();
        }

        List<Long> returnedIssueIds =
                issues.stream()
                        .filter(issue -> issue.getIssueStatus() == IssueStatus.RETURNED)
                        .map(BookIssue::getId)
                        .filter(Objects::nonNull)
                        .toList();

        Map<Long, Fine> finesByIssueId =
                returnedIssueIds.isEmpty()
                        ? Map.of()
                        : fineRepository.findByBookIssueIdIn(returnedIssueIds).stream()
                                .collect(
                                        Collectors.toMap(
                                                fine -> fine.getBookIssue().getId(),
                                                Function.identity(),
                                                (first, second) -> first));

        return issues.stream()
                .map(
                        issue ->
                                mapSingleIssue(
                                        issue,
                                        issue.getId() != null
                                                ? finesByIssueId.get(issue.getId())
                                                : null,
                                        today))
                .toList();
    }

    private BookIssueResponse mapSingleIssue(BookIssue bookIssue, Fine fine, LocalDate today) {
        if (bookIssue.getIssueStatus() == IssueStatus.RETURNED) {
            long overdueDays = bookIssue.getOverdueDays();
            BigDecimal fineAmount =
                    fine != null
                            ? fine.getAmount()
                            : (bookIssue.getFineAmount() != null
                                    ? bookIssue.getFineAmount()
                                    : ZERO_AMOUNT);
            FineStatus fineStatus = fine != null ? fine.getStatus() : null;

            return bookIssueMapper.toResponse(bookIssue, overdueDays, fineAmount, fineStatus);
        }

        FineCalculator.FineCalculationResult calculation =
                fineCalculator.calculate(bookIssue.getDueDate(), today);
        FineStatus fineStatus =
                calculation.fineAmount().compareTo(BigDecimal.ZERO) > 0 ? FineStatus.UNPAID : null;

        return bookIssueMapper.toResponse(
                bookIssue, calculation.overdueDays(), calculation.fineAmount(), fineStatus);
    }
}
