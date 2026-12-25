package com.aman.LibraryManagementSystem.dto.request;

import jakarta.validation.constraints.NotNull;

public class CreateHoldRequest {

    @NotNull(message = "Book ID is required.")
    private Long bookId;

    @NotNull(message = "Member ID is required.")
    private Long memberId;

    public CreateHoldRequest() {}

    public CreateHoldRequest(Long bookId, Long memberId) {
        this.bookId = bookId;
        this.memberId = memberId;
    }

    public Long getBookId() {
        return bookId;
    }

    public void setBookId(Long bookId) {
        this.bookId = bookId;
    }

    public Long getMemberId() {
        return memberId;
    }

    public void setMemberId(Long memberId) {
        this.memberId = memberId;
    }
}
