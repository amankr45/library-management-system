package com.aman.LibraryManagementSystem.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.aman.LibraryManagementSystem.TestcontainersConfiguration;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class BookCopyRepositoryTest {

    @Autowired private BookRepository bookRepository;

    @Autowired private BookCopyRepository bookCopyRepository;

    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    void shouldReturnAtMostFiveGroupedRowsPerBookForSingleAndBatchQueries() {
        Book book1 =
                bookRepository.save(
                        new Book(
                                "Clean Code",
                                "Robert C. Martin",
                                "9780132350884",
                                BookCategory.PROGRAMMING));
        Book book2 =
                bookRepository.save(
                        new Book(
                                "Effective Java",
                                "Joshua Bloch",
                                "9780134685991",
                                BookCategory.PROGRAMMING));
        Book bookWithoutCopies =
                bookRepository.save(
                        new Book(
                                "Legacy Book",
                                "Legacy Author",
                                "080442957X",
                                BookCategory.HISTORY));

        BookStatus[] allStatuses = BookStatus.values();
        for (int i = 0; i < 25; i++) {
            BookStatus status = allStatuses[i % allStatuses.length];
            bookCopyRepository.save(new BookCopy(book1, "B1-" + i, status));
        }
        for (int i = 0; i < 6; i++) {
            BookStatus status = (i < 4) ? BookStatus.ISSUED : BookStatus.DAMAGED;
            bookCopyRepository.save(new BookCopy(book2, "B2-" + i, status));
        }
        bookCopyRepository.flush();

        List<BookCopyStatusCount> singleBookCounts =
                bookCopyRepository.countStatusByBookId(book1.getId());
        assertThat(singleBookCounts).hasSize(5);
        assertThat(
                        singleBookCounts.stream()
                                .collect(
                                        Collectors.toMap(
                                                BookCopyStatusCount::status,
                                                BookCopyStatusCount::copyCount)))
                .containsExactlyInAnyOrderEntriesOf(
                        Map.of(
                                BookStatus.AVAILABLE, 5L,
                                BookStatus.ISSUED, 5L,
                                BookStatus.RESERVED, 5L,
                                BookStatus.DAMAGED, 5L,
                                BookStatus.LOST, 5L));

        assertThat(bookCopyRepository.countStatusByBookId(bookWithoutCopies.getId())).isEmpty();

        List<BookCopyStatusCount> batchCounts =
                bookCopyRepository.countStatusByBookIdIn(
                        List.of(book1.getId(), book2.getId(), bookWithoutCopies.getId()));
        assertThat(batchCounts).hasSize(7);
        assertThat(batchCounts.size()).isLessThanOrEqualTo(5 * 3);

        Map<Long, Map<BookStatus, Long>> grouped =
                batchCounts.stream()
                        .collect(
                                Collectors.groupingBy(
                                        BookCopyStatusCount::bookId,
                                        Collectors.toMap(
                                                BookCopyStatusCount::status,
                                                BookCopyStatusCount::copyCount)));
        assertThat(grouped.get(book1.getId())).hasSize(5);
        assertThat(grouped.get(book2.getId()))
                .containsExactlyInAnyOrderEntriesOf(
                        Map.of(BookStatus.ISSUED, 4L, BookStatus.DAMAGED, 2L));
        assertThat(grouped).doesNotContainKey(bookWithoutCopies.getId());
    }

    @Test
    void shouldHaveCompositeIndexOnBookCopiesBookIdAndStatus() {
        Integer indexCount =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM pg_indexes WHERE tablename = 'book_copies' AND"
                                + " indexname = 'idx_book_copies_book_id_status'",
                        Integer.class);
        assertThat(indexCount).isEqualTo(1);
    }
}
