package com.aman.LibraryManagementSystem.entity;

import com.aman.LibraryManagementSystem.enums.BookStatus;
import jakarta.persistence.*;

@Entity
@Table(
        name = "book_copies",
        indexes = {
            @Index(name = "idx_book_copies_book_id_id", columnList = "book_id, id"),
            @Index(name = "idx_book_copies_book_id_status_id", columnList = "book_id, status, id")
        })
public class BookCopy {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "bookCopySeqGen")
    @SequenceGenerator(name = "bookCopySeqGen", sequenceName = "book_copy_seq", allocationSize = 1)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_id", nullable = false)
    private Book book;

    @Column(name = "barcode", nullable = false, unique = true, length = 64)
    private String barcode;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private BookStatus status;

    @Version private Long version;

    protected BookCopy() {}

    public BookCopy(Book book, String barcode, BookStatus status) {
        this.book = book;
        this.barcode = barcode;
        this.status = status != null ? status : BookStatus.AVAILABLE;
    }

    public Long getId() {
        return id;
    }

    public Book getBook() {
        return book;
    }

    public void setBook(Book book) {
        this.book = book;
    }

    public String getBarcode() {
        return barcode;
    }

    public void setBarcode(String barcode) {
        this.barcode = barcode;
    }

    public BookStatus getStatus() {
        return status;
    }

    public void setStatus(BookStatus status) {
        this.status = status;
    }

    public Long getVersion() {
        return version;
    }
}
