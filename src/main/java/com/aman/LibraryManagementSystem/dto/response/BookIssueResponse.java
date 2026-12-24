package com.aman.LibraryManagementSystem.dto.response;

import com.aman.LibraryManagementSystem.enums.IssueStatus;

import java.time.LocalDate;

public class BookIssueResponse {
    private Long id;
    private Long bookId;
    private Long copyId;
    private String copyBarcode;
    private Long memberId;
    private LocalDate issueDate;
    private LocalDate dueDate;
    private LocalDate returnDate;
    private IssueStatus issueStatus;
    private int renewalCount;

    public BookIssueResponse(
        Long id,
        Long bookId,
        Long memberId,
        LocalDate issueDate,
        LocalDate dueDate,
        LocalDate returnDate,
        IssueStatus issueStatus
    ){
        this(id, bookId, null, null, memberId, issueDate, dueDate, returnDate, issueStatus);
    }

    public BookIssueResponse(
        Long id,
        Long bookId,
        Long copyId,
        String copyBarcode,
        Long memberId,
        LocalDate issueDate,
        LocalDate dueDate,
        LocalDate returnDate,
        IssueStatus issueStatus
    ){
        this.id = id;
        this.bookId = bookId;
        this.copyId = copyId;
        this.copyBarcode = copyBarcode;
        this.memberId = memberId;
        this.issueDate = issueDate;
        this.dueDate = dueDate;
        this.returnDate = returnDate;
        this.issueStatus = issueStatus;
        this.renewalCount = renewalCount;
    }

    public Long getId() {
        return id;
    }

    public Long getBookId() {
        return bookId;
    }

    public Long getCopyId() {
        return copyId;
    }

    public String getCopyBarcode() {
        return copyBarcode;
    }

    public Long getMemberId() {
        return memberId;
    }

    public LocalDate getIssueDate() {
        return issueDate;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public LocalDate getReturnDate() {
        return returnDate;
    }

    public IssueStatus getIssueStatus() {
        return issueStatus;
    }

    public int getRenewalCount() {
        return renewalCount;
    }
}
