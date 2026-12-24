package com.aman.LibraryManagementSystem.service.impl;

import com.aman.LibraryManagementSystem.config.FineProperties;
import com.aman.LibraryManagementSystem.dto.request.BookIssueRequest;
import com.aman.LibraryManagementSystem.dto.response.BookIssuePageResponse;
import com.aman.LibraryManagementSystem.dto.response.BookIssueResponse;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.entity.BookIssue;
import com.aman.LibraryManagementSystem.entity.Fine;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.enums.FineStatus;
import com.aman.LibraryManagementSystem.enums.IssueStatus;
import com.aman.LibraryManagementSystem.exception.book.BookCopyNotFoundException;
import com.aman.LibraryManagementSystem.exception.book.BookNotFoundException;
import com.aman.LibraryManagementSystem.exception.issue.BookAlreadyIssuedException;
import com.aman.LibraryManagementSystem.exception.issue.BookAlreadyReturnedException;
import com.aman.LibraryManagementSystem.exception.issue.BookIssueNotFoundException;
import com.aman.LibraryManagementSystem.exception.issue.BorrowingLimitExceededException;
import com.aman.LibraryManagementSystem.exception.issue.RenewalNotAllowedException;
import com.aman.LibraryManagementSystem.exception.member.MemberNotActiveException;
import com.aman.LibraryManagementSystem.exception.member.MemberNotFoundException;
import com.aman.LibraryManagementSystem.exception.policy.CirculationPolicyNotFoundException;
import com.aman.LibraryManagementSystem.mapper.BookIssueMapper;
import com.aman.LibraryManagementSystem.repository.BookCopyRepository;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import com.aman.LibraryManagementSystem.repository.FineRepository;
import com.aman.LibraryManagementSystem.repository.MemberRepository;
import com.aman.LibraryManagementSystem.repository.specification.BookIssueSpecifications;
import com.aman.LibraryManagementSystem.service.BookIssueService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class BookIssueServiceImpl implements BookIssueService {

    private static final long ISSUE_DURATION_DAYS = 14;
    private static final BigDecimal ZERO_AMOUNT =
            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final BookIssueRepository bookIssueRepository;
    private final BookRepository bookRepository;
    private final BookCopyRepository bookCopyRepository;
    private final MemberRepository memberRepository;
    private final FineRepository fineRepository;
    private final BookIssueMapper bookIssueMapper;
    private final Clock clock;
    private final FineProperties fineProperties;

    public BookIssueServiceImpl(
            BookIssueRepository bookIssueRepository,
            BookRepository bookRepository,
            BookCopyRepository bookCopyRepository,
            MemberRepository memberRepository,
            BookIssueMapper bookIssueMapper,
            Clock clock,
            FineProperties fineProperties
    ){
        this.bookIssueRepository = bookIssueRepository;
        this.bookRepository = bookRepository;
        this.bookCopyRepository = bookCopyRepository;
        this.memberRepository = memberRepository;
        this.fineRepository = fineRepository;
        this.bookIssueMapper = bookIssueMapper;
        this.clock = clock;
        this.fineProperties = fineProperties;
    }

    @Override
    @Transactional
    public BookIssueResponse issueBook(BookIssueRequest request){
        Book book = bookRepository.findById(request.getBookId())
                .orElseThrow(() ->
                        new BookNotFoundException(
                                request.getBookId()
                        )
                );

        Member member = memberRepository.findById(request.getMemberId())
                .orElseThrow(() ->
                        new MemberNotFoundException(
                                request.getMemberId()
                        )
                );

        BookCopy selectedCopy;
        if (request.getCopyId() != null) {
            selectedCopy = bookCopyRepository
                    .findByIdAndBookIdForUpdate(request.getCopyId(), request.getBookId())
                    .orElseThrow(() -> new BookCopyNotFoundException(request.getBookId(), request.getCopyId()));

            if (selectedCopy.getStatus() != BookStatus.AVAILABLE) {
                throw new BookAlreadyIssuedException(
                        "Book copy cannot be issued because its current status is : "
                                + selectedCopy.getStatus()
                );
            }
        } else {
            List<BookCopy> availableCopies = bookCopyRepository.findByBookIdAndStatusForUpdate(
                    request.getBookId(),
                    BookStatus.AVAILABLE,
                    PageRequest.of(0, 1)
            );
            if (availableCopies.isEmpty()) {
                throw new BookAlreadyIssuedException(
                        "No available copies to issue for book : " + request.getBookId()
                );
            }
            selectedCopy = availableCopies.getFirst();
        }

        if (member.getStatus() != MemberStatus.ACTIVE) {
            throw new MemberNotActiveException(request.getMemberId(), member.getStatus());
        }

        CirculationPolicy policy = circulationPolicyRepository.findById(member.getMembershipType())
                .orElseThrow(() -> new CirculationPolicyNotFoundException(member.getMembershipType()));

        long activeLoanCount = bookIssueRepository.countByMemberIdAndIssueStatusIn(
                request.getMemberId(),
                ACTIVE_ISSUE_STATUSES
        );

        if (activeLoanCount >= policy.getMaxActiveLoans()) {
            throw new BorrowingLimitExceededException(
                    "Member with id : " + request.getMemberId()
                            + " has reached the maximum active loan limit of "
                            + policy.getMaxActiveLoans()
            );
        }

        LocalDate issueDate = LocalDate.now(clock);
        LocalDate dueDate = issueDate.plusDays(ISSUE_DURATION_DAYS);

        BookIssue bookIssue = bookIssueMapper.toEntity(
                request,
                book,
                selectedCopy,
                member,
                issueDate,
                dueDate,
                IssueStatus.ISSUED
        );

        selectedCopy.setStatus(BookStatus.ISSUED);
        bookCopyRepository.save(selectedCopy);

        syncBookDerivedStatus(book);

        BookIssue savedBookIssue = bookIssueRepository.save(bookIssue);

        return bookIssueMapper.toResponse(
                savedBookIssue,
                0L,
                ZERO_AMOUNT,
                null
        );
    }

    @Override
    @Transactional
    public BookIssueResponse returnBook(Long issueId){
        BookIssue bookIssue = bookIssueRepository.findById(issueId)
                .orElseThrow(() ->
                        new BookIssueNotFoundException(issueId)
                );

        if(bookIssue.getIssueStatus() == IssueStatus.RETURNED){
            throw new BookAlreadyReturnedException(
                    "Book issue has already been returned with id : " + issueId
            );
        }

        LocalDate returnDate = LocalDate.now(clock);
        int overdueDays = calculateOverdueDays(bookIssue.getDueDate(), returnDate);
        BigDecimal fineAmount = calculateFineAmount(overdueDays);

        bookIssue.setReturnDate(returnDate);
        bookIssue.setIssueStatus(IssueStatus.RETURNED);
        bookIssue.setOverdueDays(overdueDays);
        bookIssue.setFineAmount(fineAmount);
        if (fineAmount.compareTo(BigDecimal.ZERO) > 0) {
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

        return bookIssueMapper.toResponse(savedBookIssue);
    }

    private void syncBookDerivedStatus(Book book) {
        List<BookCopy> copies = bookCopyRepository.findByBookIdOrderByIdAsc(book.getId());
        book.setStatus(Book.deriveStatus(copies, book.getStatus()));
    }

    @Override
    @Transactional
    public BookIssueResponse renewBook(Long issueId) {
        BookIssue bookIssue = bookIssueRepository.findById(issueId)
                .orElseThrow(() -> new BookIssueNotFoundException(issueId));

        if (bookIssue.getIssueStatus() == IssueStatus.RETURNED) {
            throw new RenewalNotAllowedException(
                    "Cannot renew book issue with id : " + issueId + " because it has already been returned."
            );
        }

        if (bookIssue.getIssueStatus() == IssueStatus.OVERDUE
                || bookIssue.getIssueStatus() != IssueStatus.ISSUED) {
            throw new RenewalNotAllowedException(
                    "Cannot renew book issue with id : " + issueId + " because its current status is : "
                            + bookIssue.getIssueStatus()
            );
        }

        LocalDate today = LocalDate.now();
        if (bookIssue.getDueDate() != null && bookIssue.getDueDate().isBefore(today)) {
            throw new RenewalNotAllowedException(
                    "Cannot renew book issue with id : " + issueId + " because it is past its due date."
            );
        }

        Member member = bookIssue.getMember();
        if (member.getStatus() != MemberStatus.ACTIVE) {
            throw new MemberNotActiveException(member.getId(), member.getStatus());
        }

        CirculationPolicy policy = circulationPolicyRepository.findById(member.getMembershipType())
                .orElseThrow(() -> new CirculationPolicyNotFoundException(member.getMembershipType()));

        if (bookIssue.getRenewalCount() >= policy.getMaxRenewals()) {
            throw new RenewalNotAllowedException(
                    "Cannot renew book issue with id : " + issueId
                            + " because the maximum renewal limit of "
                            + policy.getMaxRenewals() + " has been reached."
            );
        }

        bookIssue.setDueDate(bookIssue.getDueDate().plusDays(policy.getRenewalDurationDays()));
        bookIssue.setRenewalCount(bookIssue.getRenewalCount() + 1);

        BookIssue savedBookIssue = bookIssueRepository.save(bookIssue);

        FineStatus fineStatus = null;
        if (calculation.fineAmount().compareTo(BigDecimal.ZERO) > 0) {
            Fine existingFine = savedBookIssue.getId() != null
                    ? fineRepository.findByBookIssueId(savedBookIssue.getId()).orElse(null)
                    : null;

            if (existingFine != null) {
                fineStatus = existingFine.getStatus();
            } else {
                Fine fine = new Fine(
                        savedBookIssue,
                        savedBookIssue.getMember(),
                        calculation.overdueDays(),
                        calculation.fineAmount(),
                        FineStatus.UNPAID,
                        returnDate
                );
                Fine savedFine = fineRepository.save(fine);
                fineStatus = savedFine != null ? savedFine.getStatus() : FineStatus.UNPAID;
            }
        }

        return bookIssueMapper.toResponse(
                savedBookIssue,
                calculation.overdueDays(),
                calculation.fineAmount(),
                fineStatus
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookIssueResponse> getAllBookIssues(){
        return bookIssueRepository.findAll()
                .stream()
                .map(this::toResponseWithOverdueStatus)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookIssueResponse> getBookIssuesByStatus(IssueStatus status){
        if (status == null) {
            return getAllBookIssues();
        }

        LocalDate today = LocalDate.now(clock);

        List<BookIssue> issues = switch (status) {
            case OVERDUE -> bookIssueRepository
                    .findByReturnDateIsNullAndDueDateBeforeOrderByDueDateAsc(today);
            case ISSUED -> bookIssueRepository
                    .findByIssueStatusAndReturnDateIsNullAndDueDateGreaterThanEqual(
                            IssueStatus.ISSUED,
                            today
                    );
            case RETURNED -> bookIssueRepository
                    .findByIssueStatus(IssueStatus.RETURNED);
        };

        return issues.stream()
                .map(this::toResponseWithOverdueStatus)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public BookIssuePageResponse getOverdueBookIssues(Pageable pageable){
        LocalDate today = LocalDate.now(clock);
        Pageable effectivePageable = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(
                        pageable.getPageNumber(),
                        pageable.getPageSize(),
                        Sort.by(Sort.Direction.ASC, "dueDate")
                );

        Page<BookIssue> overduePage = bookIssueRepository
                .findByReturnDateIsNullAndDueDateBefore(today, effectivePageable);

        List<BookIssueResponse> content = overduePage.getContent()
                .stream()
                .map(this::toResponseWithOverdueStatus)
                .toList();

        return new BookIssuePageResponse(
                content,
                overduePage.getNumber(),
                overduePage.getSize(),
                overduePage.getTotalElements(),
                overduePage.getTotalPages(),
                overduePage.isFirst(),
                overduePage.isLast()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public BookIssueResponse getBookIssueById(Long issueId){

        BookIssue bookIssue = bookIssueRepository.findById(issueId)
                .orElseThrow(() ->
                    new BookIssueNotFoundException(issueId)
                );

        return toResponseWithOverdueStatus(bookIssue);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookIssueResponse> getBookIssueHistoryByMember(Long memberId){
        memberRepository.findById(memberId)
                .orElseThrow(() ->
                    new MemberNotFoundException(memberId)
                );

        return bookIssueRepository
                .findByMemberIdOrderByIssueDateDesc(memberId)
                .stream()
                .map(this::toResponseWithOverdueStatus)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookIssueResponse> getBookIssueHistoryByBook(Long bookId){
        bookRepository.findById(bookId)
                .orElseThrow(() ->
                    new BookNotFoundException(bookId)
                );

        return bookIssueRepository
                .findByBookIdOrderByIssueDateDesc(bookId)
                .stream()
                .map(this::toResponseWithOverdueStatus)
                .toList();
    }

    private BookIssueResponse toResponseWithOverdueStatus(BookIssue bookIssue) {
        LocalDate today = LocalDate.now(clock);
        if (isActiveOverdue(bookIssue, today)) {
            int overdueDays = calculateOverdueDays(bookIssue.getDueDate(), today);
            BigDecimal estimatedFine = calculateFineAmount(overdueDays);
            return bookIssueMapper.toResponse(
                    bookIssue,
                    IssueStatus.OVERDUE,
                    overdueDays,
                    estimatedFine
            );
        }
        return bookIssueMapper.toResponse(bookIssue);
    }

    private boolean isActiveOverdue(BookIssue bookIssue, LocalDate today) {
        return bookIssue.getIssueStatus() == IssueStatus.ISSUED
                && bookIssue.getReturnDate() == null
                && bookIssue.getDueDate() != null
                && bookIssue.getDueDate().isBefore(today);
    }

    private int calculateOverdueDays(LocalDate dueDate, LocalDate referenceDate) {
        if (dueDate == null || !referenceDate.isAfter(dueDate)) {
            return 0;
        }
        long daysPastDue = ChronoUnit.DAYS.between(dueDate, referenceDate);
        int gracePeriodDays = Math.max(0, fineProperties.getGracePeriodDays());
        if (daysPastDue <= gracePeriodDays) {
            return 0;
        }
        return Math.toIntExact(daysPastDue - gracePeriodDays);
    }

    private BigDecimal calculateFineAmount(int overdueDays) {
        if (overdueDays <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal dailyRate = fineProperties.getDailyRate();
        if (dailyRate == null || dailyRate.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal fine = dailyRate.multiply(BigDecimal.valueOf(overdueDays));
        BigDecimal maxAmount = fineProperties.getMaxAmount();
        if (maxAmount != null && maxAmount.compareTo(BigDecimal.ZERO) > 0) {
            fine = fine.min(maxAmount);
        }
        return fine.setScale(2, RoundingMode.HALF_UP);
    }
}
