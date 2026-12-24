package com.aman.LibraryManagementSystem.service.impl;

import com.aman.LibraryManagementSystem.dto.request.BookIssueRequest;
import com.aman.LibraryManagementSystem.dto.response.BookIssueResponse;
import com.aman.LibraryManagementSystem.dto.response.CursorPageResponse;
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
import com.aman.LibraryManagementSystem.util.CursorCodec;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

@Service
public class BookIssueServiceImpl implements BookIssueService {

    private static final long ISSUE_DURATION_DAYS = 14;

    private final BookIssueRepository bookIssueRepository;
    private final BookRepository bookRepository;
    private final MemberRepository memberRepository;
    private final BookIssueMapper bookIssueMapper;

    public BookIssueServiceImpl(
            BookIssueRepository bookIssueRepository,
            BookRepository bookRepository,
            MemberRepository memberRepository,
            BookIssueMapper bookIssueMapper
    ){
        this.bookIssueRepository = bookIssueRepository;
        this.bookRepository = bookRepository;
        this.memberRepository = memberRepository;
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

        if(book.getStatus() != BookStatus.AVAILABLE){
            throw new BookAlreadyIssuedException(
                    "Book cannot be issued because its current status is : "
                    + book.getStatus()
            );
        }

        LocalDate issueDate = LocalDate.now();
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

        LocalDate returnDate = LocalDate.now();

        bookIssue.setReturnDate(returnDate);
        bookIssue.setIssueStatus(IssueStatus.RETURNED);

        Book book = bookIssue.getBook();
        book.setStatus(BookStatus.AVAILABLE);

        BookIssue savedBookIssue = bookIssueRepository.save(bookIssue);

        return bookIssueMapper.toResponse(savedBookIssue);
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
    public BookIssueResponse getBookIssueById(Long issueId){

        BookIssue bookIssue = bookIssueRepository.findById(issueId)
                .orElseThrow(() ->
                    new BookIssueNotFoundException(issueId)
                );

        return bookIssueMapper.toResponse(bookIssue);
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
        List<BookIssueResponse> content = pageItems.stream()
                .map(bookIssueMapper::toResponse)
                .toList();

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
}
