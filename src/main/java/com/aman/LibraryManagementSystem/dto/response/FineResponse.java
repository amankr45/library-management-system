package com.aman.LibraryManagementSystem.dto.response;

import com.aman.LibraryManagementSystem.enums.FineStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

public class FineResponse {
    private Long id;
    private Long bookIssueId;
    private Long memberId;
    private Long overdueDays;
    private BigDecimal amount;
    private FineStatus status;
    private LocalDate assessedDate;
    private LocalDate settledDate;
    private String waiverReason;

    public FineResponse(
            Long id,
            Long bookIssueId,
            Long memberId,
            Long overdueDays,
            BigDecimal amount,
            FineStatus status,
            LocalDate assessedDate,
            LocalDate settledDate,
            String waiverReason
    ) {
        this.id = id;
        this.bookIssueId = bookIssueId;
        this.memberId = memberId;
        this.overdueDays = overdueDays;
        this.amount = amount;
        this.status = status;
        this.assessedDate = assessedDate;
        this.settledDate = settledDate;
        this.waiverReason = waiverReason;
    }

    public Long getId() {
        return id;
    }

    public Long getBookIssueId() {
        return bookIssueId;
    }

    public Long getMemberId() {
        return memberId;
    }

    public Long getOverdueDays() {
        return overdueDays;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public FineStatus getStatus() {
        return status;
    }

    public LocalDate getAssessedDate() {
        return assessedDate;
    }

    public LocalDate getSettledDate() {
        return settledDate;
    }

    public String getWaiverReason() {
        return waiverReason;
    }
}
