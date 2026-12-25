package com.aman.LibraryManagementSystem.dto.response;

import com.aman.LibraryManagementSystem.enums.HoldStatus;
import java.time.Instant;

public class BookHoldResponse {

    private Long id;
    private Long bookId;
    private String bookTitle;
    private Long bookCopyId;
    private String bookCopyBarcode;
    private Long memberId;
    private String memberName;
    private HoldStatus status;
    private Integer queuePosition;
    private Instant placedAt;
    private Instant readyAt;
    private Instant pickupExpiresAt;
    private Instant fulfilledAt;
    private Instant cancelledAt;

    public BookHoldResponse() {}

    public BookHoldResponse(
            Long id,
            Long bookId,
            String bookTitle,
            Long bookCopyId,
            String bookCopyBarcode,
            Long memberId,
            String memberName,
            HoldStatus status,
            Integer queuePosition,
            Instant placedAt,
            Instant readyAt,
            Instant pickupExpiresAt,
            Instant fulfilledAt,
            Instant cancelledAt) {
        this.id = id;
        this.bookId = bookId;
        this.bookTitle = bookTitle;
        this.bookCopyId = bookCopyId;
        this.bookCopyBarcode = bookCopyBarcode;
        this.memberId = memberId;
        this.memberName = memberName;
        this.status = status;
        this.queuePosition = queuePosition;
        this.placedAt = placedAt;
        this.readyAt = readyAt;
        this.pickupExpiresAt = pickupExpiresAt;
        this.fulfilledAt = fulfilledAt;
        this.cancelledAt = cancelledAt;
    }

    public Long getId() {
        return id;
    }

    public Long getBookId() {
        return bookId;
    }

    public String getBookTitle() {
        return bookTitle;
    }

    public Long getBookCopyId() {
        return bookCopyId;
    }

    public String getBookCopyBarcode() {
        return bookCopyBarcode;
    }

    public Long getMemberId() {
        return memberId;
    }

    public String getMemberName() {
        return memberName;
    }

    public HoldStatus getStatus() {
        return status;
    }

    public Integer getQueuePosition() {
        return queuePosition;
    }

    public Instant getPlacedAt() {
        return placedAt;
    }

    public Instant getReadyAt() {
        return readyAt;
    }

    public Instant getPickupExpiresAt() {
        return pickupExpiresAt;
    }

    public Instant getFulfilledAt() {
        return fulfilledAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }
}
