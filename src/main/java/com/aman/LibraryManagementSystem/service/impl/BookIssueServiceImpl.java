package com.aman.LibraryManagementSystem.service.impl;

import com.aman.LibraryManagementSystem.dto.request.BookIssueRequest;
import com.aman.LibraryManagementSystem.dto.response.BookIssuePageResponse;
import com.aman.LibraryManagementSystem.dto.response.BookIssueResponse;
import com.aman.LibraryManagementSystem.dto.response.CursorPageResponse;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.entity.BookIssue;
import com.aman.LibraryManagementSystem.entity.CirculationPolicy;
import com.aman.LibraryManagementSystem.entity.Fine;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.enums.FineStatus;
import com.aman.LibraryManagementSystem.enums.IssueStatus;
import com.aman.LibraryManagementSystem.enums.MemberStatus;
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
import com.aman.LibraryManagementSystem.repository.CirculationPolicyRepository;
import com.aman.LibraryManagementSystem.repository.FineRepository;
import com.aman.LibraryManagementSystem.repository.MemberRepository;
import com.aman.LibraryManagementSystem.repository.specification.BookIssueSpecifications;
import com.aman.LibraryManagementSystem.service.BookIssueService;
import com.aman.LibraryManagementSystem.service.FineCalculator;
import com.aman.LibraryManagementSystem.service.FineCalculator.FineCalculationResult;
import com.aman.LibraryManagementSystem.util.CursorCodec;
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

    private static final List<IssueStatus> ACTIVE_ISSUE_STATUSES = List.of(
            IssueStatus.ISSUED,
            IssueStatus.OVERDUE
    );
    private static final BigDecimal ZERO_AMOUNT =
            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final BookIssueRepository bookIssueRepository;
    private final BookRepository bookRepository;
    private final BookCopyRepository bookCopyRepository;
    private final MemberRepository memberRepository;
    private final CirculationPolicyRepository circulationPolicyRepository;
    private final FineRepository fineRepository;
    private final BookIssueMapper bookIssueMapper;
    private final FineCalculator fineCalculator;
    private final Clock clock;

    public BookIssueServiceImpl(
            BookIssueRepository bookIssueRepository,
            BookRepository bookRepository,
            BookCopyRepository bookCopyRepository,
            MemberRepository memberRepository,
            CirculationPolicyRepository circulationPolicyRepository,
            FineRepository fineRepository,
            BookIssueMapper bookIssueMapper,
            FineCalculator fineCalculator,
            Clock clock
    ){
        this.bookIssueRepository = bookIssueRepository;
        this.bookRepository = bookRepository;
        this.bookCopyRepository = bookCopyRepository;
        this.memberRepository = memberRepository;
        this.circulationPolicyRepository = circulationPolicyRepository;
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
        LocalDate dueDate = issueDate.plusDays(policy.getLoanDurationDays());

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
        FineCalculationResult calculation =
                fineCalculator.calculate(bookIssue.getDueDate(), returnDate);

        bookIssue.setReturnDate(returnDate);
        bookIssue.setIssueStatus(IssueStatus.RETURNED);
        bookIssue.setOverdueDays(calculation.overdueDays());
        bookIssue.setFineAmount(calculation.fineAmount());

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

        LocalDate today = LocalDate.now(clock);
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

        return bookIssueMapper.toResponse(
                savedBookIssue,
                0L,
                ZERO_AMOUNT,
                null
        );
    }

    @Override
    @Transactional(readOnly = true)
    public CursorPageResponse<BookIssueResponse> getAllBookIssues(String cursor, Integer limit){
        int effectiveLimit = CursorCodec.resolveLimit(limit);
        CursorCodec.BookIssueCursor decodedCursor = cursor == null
                ? null
                : CursorCodec.decodeBookIssueCursor(cursor);

        Pageable fetchLimit = PageRequest.of(0, effectiveLimit + 1);
        List<BookIssue> fetched = decodedCursor == null
                ? bookIssueRepository.findFirstPage(fetchLimit)
                : bookIssueRepository.findNextPage(
                        decodedCursor.issueDate(),
                        decodedCursor.id(),
                        fetchLimit
                );

        return buildCursorPageResponse(fetched, effectiveLimit);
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
    public CursorPageResponse<BookIssueResponse> getBookIssueHistoryByMember(
            Long memberId,
            String cursor,
            Integer limit
    ){
        int effectiveLimit = CursorCodec.resolveLimit(limit);
        CursorCodec.BookIssueCursor decodedCursor = cursor == null
                ? null
                : CursorCodec.decodeBookIssueCursor(cursor);

        memberRepository.findById(memberId)
                .orElseThrow(() ->
                    new MemberNotFoundException(memberId)
                );

        Pageable fetchLimit = PageRequest.of(0, effectiveLimit + 1);
        List<BookIssue> fetched = decodedCursor == null
                ? bookIssueRepository.findMemberHistoryFirstPage(memberId, fetchLimit)
                : bookIssueRepository.findMemberHistoryNextPage(
                        memberId,
                        decodedCursor.issueDate(),
                        decodedCursor.id(),
                        fetchLimit
                );

        return buildCursorPageResponse(fetched, effectiveLimit);
    }

    @Override
    @Transactional(readOnly = true)
    public CursorPageResponse<BookIssueResponse> getBookIssueHistoryByBook(
            Long bookId,
            String cursor,
            Integer limit
    ){
        int effectiveLimit = CursorCodec.resolveLimit(limit);
        CursorCodec.BookIssueCursor decodedCursor = cursor == null
                ? null
                : CursorCodec.decodeBookIssueCursor(cursor);

        bookRepository.findById(bookId)
                .orElseThrow(() ->
                    new BookNotFoundException(bookId)
                );

        Pageable fetchLimit = PageRequest.of(0, effectiveLimit + 1);
        List<BookIssue> fetched = decodedCursor == null
                ? bookIssueRepository.findBookHistoryFirstPage(bookId, fetchLimit)
                : bookIssueRepository.findBookHistoryNextPage(
                        bookId,
                        decodedCursor.issueDate(),
                        decodedCursor.id(),
                        fetchLimit
                );

        return buildCursorPageResponse(fetched, effectiveLimit);
    }

    private CursorPageResponse<BookIssueResponse> buildCursorPageResponse(
            List<BookIssue> fetched,
            int limit
    ) {
        boolean hasNext = fetched.size() > limit;
        List<BookIssue> pageItems = hasNext ? fetched.subList(0, limit) : fetched;
        List<BookIssueResponse> content = mapIssuesWithFineDetails(pageItems, LocalDate.now(clock));

        String nextCursor = null;
        if (hasNext && !pageItems.isEmpty()) {
            BookIssue lastItem = pageItems.get(pageItems.size() - 1);
            nextCursor = CursorCodec.encodeBookIssueCursor(
                    lastItem.getIssueDate(),
                    lastItem.getId()
            );
        }

        return new CursorPageResponse<>(
                content,
                content.size(),
                hasNext,
                nextCursor
        );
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
