package com.aman.LibraryManagementSystem.service;

import com.aman.LibraryManagementSystem.dto.request.BookIssueRequest;
import com.aman.LibraryManagementSystem.dto.response.BookIssueResponse;
import com.aman.LibraryManagementSystem.dto.response.CursorPageResponse;

public interface BookIssueService {
    BookIssueResponse issueBook(BookIssueRequest request);

    BookIssueResponse returnBook(Long issueId);

    CursorPageResponse<BookIssueResponse> getAllBookIssues(String cursor, Integer limit);

    BookIssueResponse getBookIssueById(Long issueId);

    CursorPageResponse<BookIssueResponse> getBookIssueHistoryByMember(
            Long memberId,
            String cursor,
            Integer limit
    );

    CursorPageResponse<BookIssueResponse> getBookIssueHistoryByBook(
            Long bookId,
            String cursor,
            Integer limit
    );
}
