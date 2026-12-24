package com.aman.LibraryManagementSystem.service;

import com.aman.LibraryManagementSystem.dto.request.BookIssueRequest;
import com.aman.LibraryManagementSystem.dto.response.BookIssuePageResponse;
import com.aman.LibraryManagementSystem.dto.response.BookIssueResponse;
import com.aman.LibraryManagementSystem.enums.IssueStatus;
import java.util.List;
import org.springframework.data.domain.Pageable;

public interface BookIssueService {
    BookIssueResponse issueBook(BookIssueRequest request);

    BookIssueResponse returnBook(Long issueId);

    BookIssueResponse renewBook(Long issueId);

    BookIssuePageResponse getBookIssues(
            IssueStatus status, Long memberId, Long bookId, Boolean overdueOnly, Pageable pageable);

    BookIssuePageResponse getOverdueBookIssues(Pageable pageable);

    List<BookIssueResponse> getBookIssuesByStatus(IssueStatus status);

    BookIssuePageResponse getOverdueBookIssues(Pageable pageable);

    BookIssueResponse getBookIssueById(Long issueId);

    List<BookIssueResponse> getBookIssueHistoryByMember(Long memberId);

    List<BookIssueResponse> getBookIssueHistoryByBook(Long bookId);
}
