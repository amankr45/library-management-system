package com.aman.LibraryManagementSystem.dto.response;

import com.aman.LibraryManagementSystem.enums.FineStatus;
import com.aman.LibraryManagementSystem.enums.IssueStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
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
    private long overdueDays;
    private BigDecimal fineAmount;
    private boolean finePaid;
    private FineStatus fineStatus;
    private int renewalCount;

    public BookIssueResponse(
            Long id,
            Long bookId,
            Long memberId,
            LocalDate issueDate,
            LocalDate dueDate,
            LocalDate returnDate,
            IssueStatus issueStatus) {
        this(
                id,
                bookId,
                null,
                null,
                memberId,
                issueDate,
                dueDate,
                returnDate,
                issueStatus,
                0L,
                BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                false,
                null,
                0);
    }

    public BookIssueResponse(
            Long id,
            Long bookId,
            Long memberId,
            LocalDate issueDate,
            LocalDate dueDate,
            LocalDate returnDate,
            IssueStatus issueStatus,
            int renewalCount) {
        this(
                id,
                bookId,
                null,
                null,
                memberId,
                issueDate,
                dueDate,
                returnDate,
                issueStatus,
                0L,
                BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                false,
                null,
                renewalCount);
    }

    public BookIssueResponse(
            Long id,
            Long bookId,
            Long memberId,
            LocalDate issueDate,
            LocalDate dueDate,
            LocalDate returnDate,
            IssueStatus issueStatus,
            int overdueDays,
            BigDecimal fineAmount,
            boolean finePaid) {
        this(
                id,
                bookId,
                null,
                null,
                memberId,
                issueDate,
                dueDate,
                returnDate,
                issueStatus,
                overdueDays,
                fineAmount,
                finePaid,
                finePaid ? FineStatus.PAID : null,
                0);
    }

    public BookIssueResponse(
            Long id,
            Long bookId,
            Long memberId,
            LocalDate issueDate,
            LocalDate dueDate,
            LocalDate returnDate,
            IssueStatus issueStatus,
            Long overdueDays,
            BigDecimal fineAmount,
            FineStatus fineStatus) {
        this(
                id,
                bookId,
                null,
                null,
                memberId,
                issueDate,
                dueDate,
                returnDate,
                issueStatus,
                overdueDays != null ? overdueDays : 0L,
                fineAmount,
                fineStatus == FineStatus.PAID,
                fineStatus,
                0);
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
            IssueStatus issueStatus,
            long overdueDays,
            BigDecimal fineAmount,
            boolean finePaid,
            FineStatus fineStatus,
            int renewalCount) {
        this.id = id;
        this.bookId = bookId;
        this.copyId = copyId;
        this.copyBarcode = copyBarcode;
        this.memberId = memberId;
        this.issueDate = issueDate;
        this.dueDate = dueDate;
        this.returnDate = returnDate;
        this.issueStatus = issueStatus;
        this.overdueDays = overdueDays;
        this.fineAmount = fineAmount;
        this.finePaid = finePaid;
        this.fineStatus = fineStatus;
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

    public long getOverdueDays() {
        return overdueDays;
    }

    public BigDecimal getFineAmount() {
        return fineAmount;
    }

    public boolean isFinePaid() {
        return finePaid;
    }

    public FineStatus getFineStatus() {
        return fineStatus;
    }

    public int getRenewalCount() {
        return renewalCount;
    }
}
