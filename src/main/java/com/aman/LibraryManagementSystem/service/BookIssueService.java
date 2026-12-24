package com.aman.LibraryManagementSystem.service;

import com.aman.LibraryManagementSystem.dto.request.BookIssueRequest;
import com.aman.LibraryManagementSystem.dto.response.BookIssuePageResponse;
import com.aman.LibraryManagementSystem.dto.response.BookIssueResponse;
import com.aman.LibraryManagementSystem.dto.response.CursorPageResponse;
import com.aman.LibraryManagementSystem.dto.response.PageResponse;
import com.aman.LibraryManagementSystem.enums.IssueStatus;
import org.springframework.data.domain.Pageable;

public interface BookIssueService {
    BookIssueResponse issueBook(BookIssueRequest request);

    BookIssueResponse returnBook(Long issueId);

    BookIssueResponse renewBook(Long issueId);

    PageResponse<BookIssueResponse> getAllBookIssues(Pageable pageable);

    CursorPageResponse<BookIssueResponse> getAllBookIssues(String cursor, Integer limit);

    PageResponse<BookIssueResponse> getBookIssues(
            IssueStatus status, Long memberId, Long bookId, Boolean overdueOnly, Pageable pageable);

    BookIssuePageResponse getOverdueBookIssues(Pageable pageable);

    BookIssueResponse getBookIssueById(Long issueId);

    PageResponse<BookIssueResponse> getBookIssueHistoryByMember(Long memberId, Pageable pageable);

    CursorPageResponse<BookIssueResponse> getBookIssueHistoryByMember(
            Long memberId, String cursor, Integer limit);

    PageResponse<BookIssueResponse> getBookIssueHistoryByBook(Long bookId, Pageable pageable);

    CursorPageResponse<BookIssueResponse> getBookIssueHistoryByBook(
            Long bookId, String cursor, Integer limit);
}
