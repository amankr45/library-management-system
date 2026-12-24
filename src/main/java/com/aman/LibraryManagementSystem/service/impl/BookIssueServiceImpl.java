package com.aman.LibraryManagementSystem.service.impl;

import com.aman.LibraryManagementSystem.dto.request.BookIssueRequest;
import com.aman.LibraryManagementSystem.dto.response.BookIssuePageResponse;
import com.aman.LibraryManagementSystem.dto.response.BookIssueResponse;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookIssue;
import com.aman.LibraryManagementSystem.entity.Fine;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.enums.FineStatus;
import com.aman.LibraryManagementSystem.enums.IssueStatus;
import com.aman.LibraryManagementSystem.exception.book.BookNotFoundException;
import com.aman.LibraryManagementSystem.exception.issue.BookAlreadyIssuedException;
import com.aman.LibraryManagementSystem.exception.issue.BookAlreadyReturnedException;
import com.aman.LibraryManagementSystem.exception.issue.BookIssueNotFoundException;
import com.aman.LibraryManagementSystem.exception.member.MemberNotFoundException;
import com.aman.LibraryManagementSystem.mapper.BookIssueMapper;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import com.aman.LibraryManagementSystem.repository.FineRepository;
import com.aman.LibraryManagementSystem.repository.MemberRepository;
import com.aman.LibraryManagementSystem.repository.specification.BookIssueSpecifications;
import com.aman.LibraryManagementSystem.service.BookIssueService;
import com.aman.LibraryManagementSystem.service.FineCalculator;
import com.aman.LibraryManagementSystem.service.FineCalculator.FineCalculationResult;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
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
    private final MemberRepository memberRepository;
    private final FineRepository fineRepository;
    private final BookIssueMapper bookIssueMapper;
    private final FineCalculator fineCalculator;
    private final Clock clock;

    public BookIssueServiceImpl(
            BookIssueRepository bookIssueRepository,
            BookRepository bookRepository,
            MemberRepository memberRepository,
            FineRepository fineRepository,
            BookIssueMapper bookIssueMapper,
            FineCalculator fineCalculator,
            Clock clock
    ){
        this.bookIssueRepository = bookIssueRepository;
        this.bookRepository = bookRepository;
        this.memberRepository = memberRepository;
        this.fineRepository = fineRepository;
        this.bookIssueMapper = bookIssueMapper;
        this.fineCalculator = fineCalculator;
        this.clock = clock;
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
        FineCalculationResult calculation =
                fineCalculator.calculate(bookIssue.getDueDate(), returnDate);

        bookIssue.setReturnDate(returnDate);
        bookIssue.setIssueStatus(IssueStatus.RETURNED);
        bookIssue.setOverdueDays(calculation.overdueDays());
        bookIssue.setFineAmount(calculation.fineAmount());

        Book book = bookIssue.getBook();
        book.setStatus(BookStatus.AVAILABLE);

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
    public BookIssuePageResponse getBookIssues(
            IssueStatus status,
            Long memberId,
            Long bookId,
            Boolean overdueOnly,
            Pageable pageable
    ){
        LocalDate today = LocalDate.now(clock);

        Specification<BookIssue> specification = Specification.allOf(
                BookIssueSpecifications.hasStatus(status),
                BookIssueSpecifications.hasMemberId(memberId),
                BookIssueSpecifications.hasBookId(bookId),
                BookIssueSpecifications.isOverdueOnly(overdueOnly, today)
        );

        Page<BookIssue> issuePage = bookIssueRepository.findAll(specification, pageable);
        List<BookIssueResponse> content = mapIssuesWithFineDetails(issuePage.getContent(), today);

        return new BookIssuePageResponse(
                content,
                issuePage.getNumber(),
                issuePage.getSize(),
                issuePage.getTotalElements(),
                issuePage.getTotalPages(),
                issuePage.isFirst(),
                issuePage.isLast()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public BookIssuePageResponse getOverdueBookIssues(Pageable pageable){
        Pageable effectivePageable = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(
                        pageable.getPageNumber(),
                        pageable.getPageSize(),
                        Sort.by(Sort.Direction.ASC, "dueDate")
                );

        return getBookIssues(null, null, null, Boolean.TRUE, effectivePageable);
    }

    @Override
    @Transactional(readOnly = true)
    public BookIssueResponse getBookIssueById(Long issueId){

        BookIssue bookIssue = bookIssueRepository.findById(issueId)
                .orElseThrow(() ->
                    new BookIssueNotFoundException(issueId)
                );

        LocalDate today = LocalDate.now(clock);
        Fine fine = (bookIssue.getIssueStatus() == IssueStatus.RETURNED && bookIssue.getId() != null)
                ? fineRepository.findByBookIssueId(bookIssue.getId()).orElse(null)
                : null;

        return mapSingleIssue(bookIssue, fine, today);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookIssueResponse> getBookIssueHistoryByMember(Long memberId){
        memberRepository.findById(memberId)
                .orElseThrow(() ->
                    new MemberNotFoundException(memberId)
                );

        List<BookIssue> issues = bookIssueRepository
                .findByMemberIdOrderByIssueDateDesc(memberId);

        return mapIssuesWithFineDetails(issues, LocalDate.now(clock));
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookIssueResponse> getBookIssueHistoryByBook(Long bookId){
        bookRepository.findById(bookId)
                .orElseThrow(() ->
                    new BookNotFoundException(bookId)
                );

        List<BookIssue> issues = bookIssueRepository
                .findByBookIdOrderByIssueDateDesc(bookId);

        return mapIssuesWithFineDetails(issues, LocalDate.now(clock));
    }

    private List<BookIssueResponse> mapIssuesWithFineDetails(
            List<BookIssue> issues,
            LocalDate today
    ) {
        if (issues.isEmpty()) {
            return List.of();
        }

        List<Long> returnedIssueIds = issues.stream()
                .filter(issue -> issue.getIssueStatus() == IssueStatus.RETURNED)
                .map(BookIssue::getId)
                .filter(Objects::nonNull)
                .toList();

        Map<Long, Fine> finesByIssueId = returnedIssueIds.isEmpty()
                ? Map.of()
                : fineRepository.findByBookIssueIdIn(returnedIssueIds)
                        .stream()
                        .collect(Collectors.toMap(
                                fine -> fine.getBookIssue().getId(),
                                Function.identity(),
                                (first, second) -> first
                        ));

        return issues.stream()
                .map(issue -> mapSingleIssue(
                        issue,
                        issue.getId() != null ? finesByIssueId.get(issue.getId()) : null,
                        today
                ))
                .toList();
    }

    private BookIssueResponse mapSingleIssue(
            BookIssue bookIssue,
            Fine fine,
            LocalDate today
    ) {
        if (bookIssue.getIssueStatus() == IssueStatus.RETURNED) {
            long overdueDays = bookIssue.getOverdueDays() != null
                    ? bookIssue.getOverdueDays()
                    : 0L;
            BigDecimal fineAmount = fine != null
                    ? fine.getAmount()
                    : (bookIssue.getFineAmount() != null ? bookIssue.getFineAmount() : ZERO_AMOUNT);
            FineStatus fineStatus = fine != null ? fine.getStatus() : null;

            return bookIssueMapper.toResponse(
                    bookIssue,
                    overdueDays,
                    fineAmount,
                    fineStatus
            );
        }

        FineCalculationResult activeCalculation =
                fineCalculator.calculate(bookIssue.getDueDate(), today);
        FineStatus activeFineStatus =
                activeCalculation.fineAmount().compareTo(BigDecimal.ZERO) > 0
                        ? FineStatus.UNPAID
                        : null;

        return bookIssueMapper.toResponse(
                bookIssue,
                activeCalculation.overdueDays(),
                activeCalculation.fineAmount(),
                activeFineStatus
        );
    }
}
