package com.aman.LibraryManagementSystem.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.aman.LibraryManagementSystem.dto.response.BookResponse;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.mapper.BookMapper;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BookDeriveStatusTest {

    private final BookMapper bookMapper = new BookMapper();

    @Test
    void shouldMatchCollectionOverloadAcrossAllPrecedenceBranches() {
        Book book =
                new Book(
                        "Clean Code",
                        "Robert C. Martin",
                        "9780132350884",
                        BookCategory.PROGRAMMING);

        List<List<BookStatus>> combinations =
                List.of(
                        List.of(
                                BookStatus.AVAILABLE,
                                BookStatus.ISSUED,
                                BookStatus.RESERVED,
                                BookStatus.DAMAGED,
                                BookStatus.LOST),
                        List.of(
                                BookStatus.ISSUED,
                                BookStatus.RESERVED,
                                BookStatus.DAMAGED,
                                BookStatus.LOST),
                        List.of(BookStatus.RESERVED, BookStatus.DAMAGED, BookStatus.LOST),
                        List.of(BookStatus.DAMAGED, BookStatus.LOST),
                        List.of(BookStatus.LOST),
                        List.of(BookStatus.AVAILABLE, BookStatus.LOST),
                        List.of(BookStatus.ISSUED, BookStatus.DAMAGED),
                        List.of(BookStatus.RESERVED, BookStatus.LOST),
                        List.of());

        BookStatus[] expected = {
            BookStatus.AVAILABLE,
            BookStatus.ISSUED,
            BookStatus.RESERVED,
            BookStatus.DAMAGED,
            BookStatus.LOST,
            BookStatus.AVAILABLE,
            BookStatus.ISSUED,
            BookStatus.RESERVED,
            BookStatus.DAMAGED
        };

        for (int i = 0; i < combinations.size(); i++) {
            List<BookStatus> statuses = combinations.get(i);
            List<BookCopy> copies = new ArrayList<>();
            Map<BookStatus, Long> counts = new EnumMap<>(BookStatus.class);
            int idx = 0;
            for (BookStatus status : statuses) {
                copies.add(new BookCopy(book, "BC-" + i + "-" + idx++, status));
                counts.merge(status, 1L, Long::sum);
            }

            BookStatus fromCollection = Book.deriveStatus(copies, BookStatus.DAMAGED);
            BookStatus fromCounts = Book.deriveStatus(counts, BookStatus.DAMAGED);

            assertThat(fromCounts).isEqualTo(expected[i]);
            assertThat(fromCounts).isEqualTo(fromCollection);
        }
    }

    @Test
    void shouldHandleNullEmptyAndZeroCountFallbackIdentically() {
        assertThat(Book.deriveStatus((Map<BookStatus, Long>) null, BookStatus.RESERVED))
                .isEqualTo(BookStatus.RESERVED);
        assertThat(Book.deriveStatus((Map<BookStatus, Long>) null, null))
                .isEqualTo(BookStatus.AVAILABLE);
        assertThat(Book.deriveStatus(Map.of(), BookStatus.LOST)).isEqualTo(BookStatus.LOST);
        assertThat(Book.deriveStatus(Map.of(), null)).isEqualTo(BookStatus.AVAILABLE);

        Map<BookStatus, Long> zeroCounts = new EnumMap<>(BookStatus.class);
        zeroCounts.put(BookStatus.AVAILABLE, 0L);
        zeroCounts.put(BookStatus.ISSUED, 0L);
        assertThat(Book.deriveStatus(zeroCounts, BookStatus.DAMAGED)).isEqualTo(BookStatus.DAMAGED);
        assertThat(Book.deriveStatus(zeroCounts, null)).isEqualTo(BookStatus.AVAILABLE);
    }

    @Test
    void shouldMapBookResponseFromStatusCountsIdenticallyToCollectionOverload() {
        Book book =
                new Book(
                        "Effective Java",
                        "Joshua Bloch",
                        "9780134685991",
                        BookCategory.PROGRAMMING);

        List<BookCopy> copies =
                List.of(
                        new BookCopy(book, "EJ-1", BookStatus.AVAILABLE),
                        new BookCopy(book, "EJ-2", BookStatus.AVAILABLE),
                        new BookCopy(book, "EJ-3", BookStatus.ISSUED),
                        new BookCopy(book, "EJ-4", BookStatus.DAMAGED),
                        new BookCopy(book, "EJ-5", BookStatus.LOST));

        Map<BookStatus, Long> counts =
                Map.of(
                        BookStatus.AVAILABLE, 2L,
                        BookStatus.ISSUED, 1L,
                        BookStatus.DAMAGED, 1L,
                        BookStatus.LOST, 1L);

        BookResponse fromCollection = bookMapper.toResponse(book, copies);
        BookResponse fromCounts = bookMapper.toResponse(book, counts);

        assertThat(fromCounts.getTitle()).isEqualTo(fromCollection.getTitle());
        assertThat(fromCounts.getAuthor()).isEqualTo(fromCollection.getAuthor());
        assertThat(fromCounts.getIsbn()).isEqualTo(fromCollection.getIsbn());
        assertThat(fromCounts.getCategory()).isEqualTo(fromCollection.getCategory());
        assertThat(fromCounts.getTotalCopies()).isEqualTo(5L);
        assertThat(fromCounts.getAvailableCopies()).isEqualTo(2L);
        assertThat(fromCounts.getStatus()).isEqualTo(BookStatus.AVAILABLE);
        assertThat(fromCounts.getTotalCopies()).isEqualTo(fromCollection.getTotalCopies());
        assertThat(fromCounts.getAvailableCopies()).isEqualTo(fromCollection.getAvailableCopies());
        assertThat(fromCounts.getStatus()).isEqualTo(fromCollection.getStatus());
    }

    @Test
    void shouldMapEmptyStatusCountsUsingBookFallbackStatus() {
        Book book = new Book("Legacy Book", "Legacy Author", "080442957X", BookCategory.HISTORY);
        book.setStatus(BookStatus.ISSUED);

        BookResponse response = bookMapper.toResponse(book, Map.of());

        assertThat(response.getTotalCopies()).isZero();
        assertThat(response.getAvailableCopies()).isZero();
        assertThat(response.getStatus()).isEqualTo(BookStatus.ISSUED);
    }
}
