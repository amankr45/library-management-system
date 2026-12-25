package com.aman.LibraryManagementSystem.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.aman.LibraryManagementSystem.TestcontainersConfiguration;
import com.aman.LibraryManagementSystem.dto.request.BookBatchItemRequest;
import com.aman.LibraryManagementSystem.dto.request.CreateBookCopiesRequest;
import com.aman.LibraryManagementSystem.dto.response.BookBatchImportResponse;
import com.aman.LibraryManagementSystem.dto.response.BookCopyResponse;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.repository.BookCopyRepository;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import com.aman.LibraryManagementSystem.service.BookService;
import jakarta.persistence.EntityManagerFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@TestPropertySource(
        properties = {
            "spring.jpa.properties.hibernate.generate_statistics=true",
            "spring.jpa.show-sql=false"
        })
class BookBatchPerformanceIntegrationTest {

    @Autowired private BookService bookService;

    @Autowired private BookRepository bookRepository;

    @Autowired private BookCopyRepository bookCopyRepository;

    @Autowired private EntityManagerFactory entityManagerFactory;

    @Autowired private JdbcTemplate jdbcTemplate;

    private Statistics statistics;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute(
                "TRUNCATE TABLE book_issues, book_copies, books RESTART IDENTITY CASCADE");
        statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
    }

    @Test
    void shouldConfigurePooledSequenceIncrementOf50ViaFlywayV8() {
        List<Map<String, Object>> sequences =
                jdbcTemplate.queryForList(
                        """
                        SELECT sequencename, increment_by
                        FROM pg_sequences
                        WHERE schemaname = 'public'
                          AND sequencename IN ('book_seq', 'book_copy_seq')
                        ORDER BY sequencename
                        """);

        assertThat(sequences).hasSize(2);
        assertThat(sequences.get(0).get("sequencename")).isEqualTo("book_copy_seq");
        assertThat(((Number) sequences.get(0).get("increment_by")).longValue()).isEqualTo(50L);
        assertThat(sequences.get(1).get("sequencename")).isEqualTo("book_seq");
        assertThat(((Number) sequences.get(1).get("increment_by")).longValue()).isEqualTo(50L);
    }

    @Test
    void shouldKeepSqlStatementsBelowRegressionGuardFor100RowImportWith5CopiesPerTitle() {
        List<BookBatchItemRequest> items = buildBatchItems(100, 5, 978015000000L);

        statistics.clear();
        BookBatchImportResponse response = bookService.importBooksBatch(items);
        long sqlStatements = statistics.getPrepareStatementCount();
        long transactions = statistics.getTransactionCount();

        assertThat(response.getTotalRows()).isEqualTo(100);
        assertThat(response.getSucceededRows()).isEqualTo(100);
        assertThat(response.getFailedRows()).isZero();
        assertThat(response.getTitlesCreated()).isEqualTo(100);
        assertThat(response.getExistingTitlesMatched()).isZero();
        assertThat(response.getCopiesCreated()).isEqualTo(500);
        assertThat(response.getErrors()).isEmpty();

        assertThat(sqlStatements)
                .as("100-row x 5-copy import must stay below 60 SQL statements")
                .isLessThan(60L);
        assertThat(transactions)
                .as("100-row import must execute in at most 2 chunked transactions")
                .isLessThanOrEqualTo(2L);
        assertThat(bookRepository.count()).isEqualTo(100L);
        assertThat(bookCopyRepository.count()).isEqualTo(500L);
    }

    @Test
    void shouldBatch1000RowImportAnd500CopyAdditionWithinTargets() {
        List<BookBatchItemRequest> items = buildBatchItems(1000, 5, 978020000000L);

        statistics.clear();
        long startNanos = System.nanoTime();
        BookBatchImportResponse response = bookService.importBooksBatch(items);
        long importDurationMs = (System.nanoTime() - startNanos) / 1_000_000L;
        long importSqlStatements = statistics.getPrepareStatementCount();
        long importTransactions = statistics.getTransactionCount();

        System.out.printf(
                "BENCHMARK_1000_ROWS: sql=%d, tx=%d, durationMs=%d, titles=%d, copies=%d%n",
                importSqlStatements,
                importTransactions,
                importDurationMs,
                response.getTitlesCreated(),
                response.getCopiesCreated());

        assertThat(response.getSucceededRows()).isEqualTo(1000);
        assertThat(response.getFailedRows()).isZero();
        assertThat(response.getTitlesCreated()).isEqualTo(1000);
        assertThat(response.getCopiesCreated()).isEqualTo(5000);
        assertThat(importSqlStatements)
                .as("1,000-row x 5-copy import must execute fewer than 350 SQL statements")
                .isLessThan(350L);
        assertThat(importTransactions)
                .as("1,000-row import must open at most 20 transactions")
                .isLessThanOrEqualTo(20L);

        Book existingBook =
                bookRepository.save(
                        new Book(
                                "Copy Benchmark Book",
                                "Benchmark Author",
                                generateValidIsbn13(978030000000L),
                                BookCategory.SCIENCE));

        CreateBookCopiesRequest copiesRequest = new CreateBookCopiesRequest();
        copiesRequest.setCount(500);

        statistics.clear();
        long copyStartNanos = System.nanoTime();
        List<BookCopyResponse> createdCopies =
                bookService.addBookCopies(existingBook.getId(), copiesRequest);
        long copyDurationMs = (System.nanoTime() - copyStartNanos) / 1_000_000L;
        long copySqlStatements = statistics.getPrepareStatementCount();
        long copyTransactions = statistics.getTransactionCount();

        System.out.printf(
                "BENCHMARK_500_COPIES: sql=%d, tx=%d, durationMs=%d, copies=%d%n",
                copySqlStatements, copyTransactions, copyDurationMs, createdCopies.size());

        assertThat(createdCopies).hasSize(500);
        assertThat(copySqlStatements)
                .as("500-copy addBookCopies must execute fewer than 35 SQL statements")
                .isLessThan(35L);
        assertThat(copyTransactions).isEqualTo(1L);
    }

    private static List<BookBatchItemRequest> buildBatchItems(
            int rows, int copiesPerRow, long isbnPrefixStart) {
        List<BookBatchItemRequest> items = new ArrayList<>(rows);
        for (int i = 0; i < rows; i++) {
            BookBatchItemRequest item = new BookBatchItemRequest();
            item.setTitle("Benchmark Book " + (i + 1));
            item.setAuthor("Benchmark Author");
            item.setIsbn(generateValidIsbn13(isbnPrefixStart + i));
            item.setCategory("PROGRAMMING");
            item.setCopies(copiesPerRow);
            items.add(item);
        }
        return items;
    }

    private static String generateValidIsbn13(long twelveDigitPrefix) {
        String prefix = String.format("%012d", twelveDigitPrefix);
        int sum = 0;
        for (int i = 0; i < 12; i++) {
            int digit = prefix.charAt(i) - '0';
            sum += (i % 2 == 0) ? digit : digit * 3;
        }
        int checkDigit = (10 - (sum % 10)) % 10;
        return prefix + checkDigit;
    }
}
