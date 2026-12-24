package com.aman.LibraryManagementSystem.service.impl;

import com.aman.LibraryManagementSystem.config.FineProperties;
import com.aman.LibraryManagementSystem.dto.request.BookIssueRequest;
import com.aman.LibraryManagementSystem.dto.response.BookIssuePageResponse;
import com.aman.LibraryManagementSystem.dto.response.BookIssueResponse;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookIssue;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.enums.IssueStatus;
import com.aman.LibraryManagementSystem.exception.book.BookNotFoundException;
import com.aman.LibraryManagementSystem.exception.issue.BookAlreadyIssuedException;
import com.aman.LibraryManagementSystem.exception.issue.BookAlreadyReturnedException;
import com.aman.LibraryManagementSystem.exception.issue.BookIssueNotFoundException;
import com.aman.LibraryManagementSystem.exception.member.MemberNotFoundException;
import com.aman.LibraryManagementSystem.mapper.BookIssueMapper;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import com.aman.LibraryManagementSystem.repository.MemberRepository;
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

@Service
public class BookIssueServiceImpl implements BookIssueService {

    private static final long ISSUE_DURATION_DAYS = 14;

    private final BookIssueRepository bookIssueRepository;
    private final BookRepository bookRepository;
    private final MemberRepository memberRepository;
    private final BookIssueMapper bookIssueMapper;
    private final Clock clock;
    private final FineProperties fineProperties;

    public BookIssueServiceImpl(
            BookIssueRepository bookIssueRepository,
            BookRepository bookRepository,
            MemberRepository memberRepository,
            BookIssueMapper bookIssueMapper,
            Clock clock,
            FineProperties fineProperties
    ){
        this.bookIssueRepository = bookIssueRepository;
        this.bookRepository = bookRepository;
        this.memberRepository = memberRepository;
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

        if(book.getStatus() != BookStatus.AVAILABLE){
            throw new BookAlreadyIssuedException(
                    "Book cannot be issued because its current status is : "
                    + book.getStatus()
            );
        }

        LocalDate issueDate = LocalDate.now(clock);
        LocalDate dueDate = issueDate.plusDays(ISSUE_DURATION_DAYS);

        BookIssue bookIssue = bookIssueMapper.toEntity(
                request,
                book,
                member,
                issueDate,
                dueDate,
                IssueStatus.ISSUED
        );

        book.setStatus(BookStatus.ISSUED);

        BookIssue savedBookIssue = bookIssueRepository.save(bookIssue);

        return bookIssueMapper.toResponse(savedBookIssue);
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
        book.setStatus(BookStatus.AVAILABLE);

        BookIssue savedBookIssue = bookIssueRepository.save(bookIssue);

        return bookIssueMapper.toResponse(savedBookIssue);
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
