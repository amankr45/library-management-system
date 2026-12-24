package com.aman.LibraryManagementSystem.dto.request;

import com.aman.LibraryManagementSystem.enums.BookStatus;
import jakarta.validation.constraints.NotNull;

public class UpdateBookCopyStatusRequest {

    @NotNull(message = "Status is required")
    private BookStatus status;

    public UpdateBookCopyStatusRequest() {
    }

    public UpdateBookCopyStatusRequest(BookStatus status) {
        this.status = status;
    }

    public BookStatus getStatus() {
        return status;
    }

    public void setStatus(BookStatus status) {
        this.status = status;
    }
}
