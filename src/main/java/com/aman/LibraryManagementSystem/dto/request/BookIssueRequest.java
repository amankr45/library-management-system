package com.aman.LibraryManagementSystem.dto.request;

import jakarta.validation.constraints.NotNull;

public class BookIssueRequest {

    @NotNull(message = "Book ID is required")
    private Long bookId;

    @NotNull(message = "Member ID is required")
    private Long memberId;

    private Long copyId;

    public BookIssueRequest(){
    }

    public BookIssueRequest(Long bookId,Long memberId){
        this(bookId, memberId, null);
    }

    public BookIssueRequest(Long bookId, Long memberId, Long copyId){
        this.bookId = bookId;
        this.memberId = memberId;
        this.copyId = copyId;
    }

    public Long getBookId() {
        return bookId;
    }

    public Long getMemberId() {
        return memberId;
    }

    public Long getCopyId() {
        return copyId;
    }

    public void setCopyId(Long copyId) {
        this.copyId = copyId;
    }
}
