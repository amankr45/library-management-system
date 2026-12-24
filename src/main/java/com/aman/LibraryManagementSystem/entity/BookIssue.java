package com.aman.LibraryManagementSystem.entity;

import com.aman.LibraryManagementSystem.enums.IssueStatus;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;


@Entity
@Table(
        name = "book_issues",
        indexes = {
                @Index(
                        name = "idx_book_issues_member_issue_date",
                        columnList = "member_id, issue_date DESC"
                ),
                @Index(
                        name = "idx_book_issues_book_issue_date",
                        columnList = "book_id, issue_date DESC"
                ),
                @Index(
                        name = "idx_book_issues_issue_date",
                        columnList = "issue_date DESC"
                )
        }
)
public class BookIssue {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    @SequenceGenerator(
            name = "bookIssueSeqGen",
            sequenceName = "book_issue_sequence",
            allocationSize = 1
    )
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY,optional = false)
    @JoinColumn(name = "book_id",nullable = false)
    private Book book;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "book_copy_id")
    private BookCopy bookCopy;

    @ManyToOne(fetch = FetchType.LAZY,optional = false)
    @JoinColumn(name = "member_id",nullable = false)
    private Member member;

    @Column(nullable = false)
    private LocalDate issueDate;

    @Column(nullable = false)
    private LocalDate dueDate;

    @Column
    private LocalDate returnDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private IssueStatus issueStatus;

    @Column(name = "overdue_days", nullable = false)
    private int overdueDays = 0;

    @Column(name = "fine_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal fineAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    @Column(name = "fine_paid", nullable = false)
    private boolean finePaid = false;

    @Column(nullable = false)
    private int renewalCount = 0;

    protected BookIssue(){
    }

    public BookIssue(
            Book book,
            Member member,
            LocalDate issueDate,
            LocalDate dueDate,
            LocalDate returnDate,
            IssueStatus issueStatus
    ){
        this(book, null, member, issueDate, dueDate, returnDate, issueStatus);
    }

    public BookIssue(
            Book book,
            BookCopy bookCopy,
            Member member,
            LocalDate issueDate,
            LocalDate dueDate,
            LocalDate returnDate,
            IssueStatus issueStatus
    ){
        this.book = book;
        this.bookCopy = bookCopy;
        this.member = member;
        this.issueDate = issueDate;
        this.dueDate = dueDate;
        this.returnDate = returnDate;
        this.issueStatus = issueStatus;
        this.overdueDays = 0;
        this.fineAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        this.finePaid = false;
    }

    public Long getId() {
        return id;
    }

    public Book getBook() {
        return book;
    }

    public BookCopy getBookCopy() {
        return bookCopy;
    }

    public void setBookCopy(BookCopy bookCopy) {
        this.bookCopy = bookCopy;
    }

    public Member getMember() {
        return member;
    }

    public LocalDate getIssueDate() {
        return issueDate;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDate dueDate) {
        this.dueDate = dueDate;
    }

    public LocalDate getReturnDate() {
        return returnDate;
    }

    public IssueStatus getIssueStatus() {
        return issueStatus;
    }

    public int getOverdueDays() {
        return overdueDays;
    }

    public BigDecimal getFineAmount() {
        return fineAmount;
    }

    public boolean isFinePaid() {
        return finePaid;
    }

    public int getRenewalCount() {
        return renewalCount;
    }

    public void setRenewalCount(int renewalCount) {
        this.renewalCount = renewalCount;
    }

    public void setReturnDate(LocalDate returnDate) {
        this.returnDate = returnDate;
    }

    public void setIssueStatus(IssueStatus issueStatus) {
        this.issueStatus = issueStatus;
    }

    public void setOverdueDays(int overdueDays) {
        this.overdueDays = overdueDays;
    }

    public void setFineAmount(BigDecimal fineAmount) {
        this.fineAmount = fineAmount;
    }

    public void setFinePaid(boolean finePaid) {
        this.finePaid = finePaid;
    }
}
