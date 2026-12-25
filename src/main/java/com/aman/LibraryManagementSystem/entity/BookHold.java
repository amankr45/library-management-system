package com.aman.LibraryManagementSystem.entity;

import com.aman.LibraryManagementSystem.enums.HoldStatus;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(
        name = "book_holds",
        indexes = {
            @Index(
                    name = "idx_book_holds_book_status_placed",
                    columnList = "book_id, status, placed_at, id"),
            @Index(name = "idx_book_holds_member_status", columnList = "member_id, status"),
            @Index(
                    name = "idx_book_holds_status_expires",
                    columnList = "status, pickup_expires_at"),
            @Index(name = "idx_book_holds_copy_status", columnList = "book_copy_id, status")
        })
public class BookHold {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "bookHoldSeqGen")
    @SequenceGenerator(name = "bookHoldSeqGen", sequenceName = "book_hold_seq", allocationSize = 1)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_id", nullable = false)
    private Book book;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "book_copy_id")
    private BookCopy bookCopy;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private HoldStatus status;

    @Column(name = "placed_at", nullable = false)
    private Instant placedAt;

    @Column(name = "ready_at")
    private Instant readyAt;

    @Column(name = "pickup_expires_at")
    private Instant pickupExpiresAt;

    @Column(name = "fulfilled_at")
    private Instant fulfilledAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Version private Long version;

    protected BookHold() {}

    public BookHold(Book book, Member member, HoldStatus status, Instant placedAt) {
        this.book = book;
        this.member = member;
        this.status = status;
        this.placedAt = placedAt;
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

    public HoldStatus getStatus() {
        return status;
    }

    public void setStatus(HoldStatus status) {
        this.status = status;
    }

    public Instant getPlacedAt() {
        return placedAt;
    }

    public Instant getReadyAt() {
        return readyAt;
    }

    public void setReadyAt(Instant readyAt) {
        this.readyAt = readyAt;
    }

    public Instant getPickupExpiresAt() {
        return pickupExpiresAt;
    }

    public void setPickupExpiresAt(Instant pickupExpiresAt) {
        this.pickupExpiresAt = pickupExpiresAt;
    }

    public Instant getFulfilledAt() {
        return fulfilledAt;
    }

    public void setFulfilledAt(Instant fulfilledAt) {
        this.fulfilledAt = fulfilledAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public void setCancelledAt(Instant cancelledAt) {
        this.cancelledAt = cancelledAt;
    }

    public Long getVersion() {
        return version;
    }
}
