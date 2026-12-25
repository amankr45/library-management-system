package com.aman.LibraryManagementSystem.entity;

import com.aman.LibraryManagementSystem.enums.FineStatus;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(
        name = "fines",
        indexes = {
            @Index(
                    name = "idx_fines_member_status_assessed_date",
                    columnList = "member_id, status, assessed_date DESC, id DESC"),
            @Index(
                    name = "idx_fines_status_assessed_date",
                    columnList = "status, assessed_date DESC, id DESC"),
            @Index(name = "idx_fines_assessed_date", columnList = "assessed_date DESC, id DESC")
        })
public class Fine {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "fineSeqGen")
    @SequenceGenerator(name = "fineSeqGen", sequenceName = "fine_sequence", allocationSize = 1)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_issue_id", nullable = false, unique = true)
    private BookIssue bookIssue;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Column(nullable = false)
    private Long overdueDays;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FineStatus status;

    @Column(nullable = false)
    private LocalDate assessedDate;

    @Column private LocalDate settledDate;

    @Column(length = 500)
    private String waiverReason;

    protected Fine() {}

    public Fine(
            BookIssue bookIssue,
            Member member,
            Long overdueDays,
            BigDecimal amount,
            FineStatus status,
            LocalDate assessedDate) {
        this.bookIssue = bookIssue;
        this.member = member;
        this.overdueDays = overdueDays;
        this.amount = amount;
        this.status = status;
        this.assessedDate = assessedDate;
    }

    public Long getId() {
        return id;
    }

    public BookIssue getBookIssue() {
        return bookIssue;
    }

    public Member getMember() {
        return member;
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

    public void setStatus(FineStatus status) {
        this.status = status;
    }

    public void setSettledDate(LocalDate settledDate) {
        this.settledDate = settledDate;
    }

    public void setWaiverReason(String waiverReason) {
        this.waiverReason = waiverReason;
    }
}
