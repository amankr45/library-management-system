package com.aman.LibraryManagementSystem.service.impl;

import com.aman.LibraryManagementSystem.dto.request.BookIssueRequest;
import com.aman.LibraryManagementSystem.dto.response.BookIssueResponse;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.entity.BookIssue;
import com.aman.LibraryManagementSystem.entity.CirculationPolicy;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.BookStatus;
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
import com.aman.LibraryManagementSystem.repository.CirculationPolicyRepository;
import com.aman.LibraryManagementSystem.repository.MemberRepository;
import com.aman.LibraryManagementSystem.service.BookIssueService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
public class BookIssueServiceImpl implements BookIssueService {

    private static final List<IssueStatus> ACTIVE_ISSUE_STATUSES = List.of(
            IssueStatus.ISSUED,
            IssueStatus.OVERDUE
    );

    private final BookIssueRepository bookIssueRepository;
    private final BookRepository bookRepository;
    private final BookCopyRepository bookCopyRepository;
    private final MemberRepository memberRepository;
    private final CirculationPolicyRepository circulationPolicyRepository;
    private final BookIssueMapper bookIssueMapper;

    public BookIssueServiceImpl(
            BookIssueRepository bookIssueRepository,
            BookRepository bookRepository,
            BookCopyRepository bookCopyRepository,
            MemberRepository memberRepository,
            CirculationPolicyRepository circulationPolicyRepository,
            BookIssueMapper bookIssueMapper
    ){
        this.bookIssueRepository = bookIssueRepository;
        this.bookRepository = bookRepository;
        this.bookCopyRepository = bookCopyRepository;
        this.memberRepository = memberRepository;
        this.circulationPolicyRepository = circulationPolicyRepository;
        this.bookIssueMapper = bookIssueMapper;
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

        LocalDate issueDate = LocalDate.now();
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

        LocalDate returnDate = LocalDate.now();

        bookIssue.setReturnDate(returnDate);
        bookIssue.setIssueStatus(IssueStatus.RETURNED);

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

        return bookIssueMapper.toResponse(savedBookIssue);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookIssueResponse> getAllBookIssues(){
        return bookIssueRepository.findAll()
                .stream()
                .map(bookIssueMapper :: toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public BookIssueResponse getBookIssueById(Long issueId){

        BookIssue bookIssue = bookIssueRepository.findById(issueId)
                .orElseThrow(() ->
                    new BookIssueNotFoundException(issueId)
                );

        return bookIssueMapper.toResponse(bookIssue);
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
                .map(bookIssueMapper :: toResponse)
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
                .map(bookIssueMapper :: toResponse)
                .toList();
    }
}
