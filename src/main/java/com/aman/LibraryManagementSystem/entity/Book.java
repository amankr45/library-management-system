package com.aman.LibraryManagementSystem.entity;

import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

@Entity
@Table(name = "books")
public class Book {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "bookSeqGen")
    @SequenceGenerator(name = "bookSeqGen", sequenceName = "book_seq", allocationSize = 1)
    private Long id;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "author", nullable = false, length = 100)
    private String author;

    @Column(name = "isbn", nullable = false, unique = true, length = 20)
    private String isbn;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false)
    private BookCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private BookStatus status;

    @OneToMany(mappedBy = "book", fetch = FetchType.LAZY)
    private List<BookIssue> bookIssues = new ArrayList<>();

    @OneToMany(
            mappedBy = "book",
            cascade = CascadeType.ALL,
            orphanRemoval = true,
            fetch = FetchType.LAZY)
    private List<BookCopy> copies = new ArrayList<>();

    protected Book() {}

    public Book(String title, String author, String isbn, BookCategory category) {
        this.title = title;
        this.author = author;
        this.isbn = isbn;
        this.category = category;
        this.status = BookStatus.AVAILABLE;
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getAuthor() {
        return author;
    }

    public void setAuthor(String author) {
        this.author = author;
    }

    public String getIsbn() {
        return isbn;
    }

    public void setIsbn(String isbn) {
        this.isbn = isbn;
    }

    public BookCategory getCategory() {
        return category;
    }

    public void setCategory(BookCategory category) {
        this.category = category;
    }

    public BookStatus getStatus() {
        return status;
    }

    public void setStatus(BookStatus status) {
        this.status = status;
    }

    public List<BookCopy> getCopies() {
        return copies;
    }

    public void addCopy(BookCopy copy) {
        copies.add(copy);
        copy.setBook(this);
    }

    public static BookStatus deriveStatus(Collection<BookCopy> copies, BookStatus fallbackStatus) {
        if (copies == null || copies.isEmpty()) {
            return fallbackStatus != null ? fallbackStatus : BookStatus.AVAILABLE;
        }
        boolean hasIssued = false;
        boolean hasReserved = false;
        boolean hasDamaged = false;
        boolean hasLost = false;
        for (BookCopy copy : copies) {
            if (copy.getStatus() == BookStatus.AVAILABLE) {
                return BookStatus.AVAILABLE;
            }
            if (copy.getStatus() == BookStatus.ISSUED) {
                hasIssued = true;
            } else if (copy.getStatus() == BookStatus.RESERVED) {
                hasReserved = true;
            } else if (copy.getStatus() == BookStatus.DAMAGED) {
                hasDamaged = true;
            } else if (copy.getStatus() == BookStatus.LOST) {
                hasLost = true;
            }
        }
        if (hasIssued) {
            return BookStatus.ISSUED;
        }
        if (hasReserved) {
            return BookStatus.RESERVED;
        }
        if (hasDamaged) {
            return BookStatus.DAMAGED;
        }
        if (hasLost) {
            return BookStatus.LOST;
        }
        return fallbackStatus != null ? fallbackStatus : BookStatus.AVAILABLE;
    }

    public static BookStatus deriveStatus(
            Map<BookStatus, Long> statusCounts, BookStatus fallbackStatus) {
        if (statusCounts == null || statusCounts.isEmpty()) {
            return fallbackStatus != null ? fallbackStatus : BookStatus.AVAILABLE;
        }
        if (hasPositiveCount(statusCounts, BookStatus.AVAILABLE)) {
            return BookStatus.AVAILABLE;
        }
        if (hasPositiveCount(statusCounts, BookStatus.ISSUED)) {
            return BookStatus.ISSUED;
        }
        if (hasPositiveCount(statusCounts, BookStatus.RESERVED)) {
            return BookStatus.RESERVED;
        }
        if (hasPositiveCount(statusCounts, BookStatus.DAMAGED)) {
            return BookStatus.DAMAGED;
        }
        if (hasPositiveCount(statusCounts, BookStatus.LOST)) {
            return BookStatus.LOST;
        }
        return fallbackStatus != null ? fallbackStatus : BookStatus.AVAILABLE;
    }

    private static boolean hasPositiveCount(Map<BookStatus, Long> statusCounts, BookStatus status) {
        Long count = statusCounts.get(status);
        return count != null && count > 0;
    }

    @Override
    public String toString() {
        return "Book{"
                + "id="
                + id
                + ", title='"
                + title
                + '\''
                + ", author='"
                + author
                + '\''
                + ", isbn='"
                + isbn
                + '\''
                + ", category="
                + category
                + ", status="
                + status
                + '}';
    }
}
