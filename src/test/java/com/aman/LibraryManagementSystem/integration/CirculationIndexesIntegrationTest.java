package com.aman.LibraryManagementSystem.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.aman.LibraryManagementSystem.TestcontainersConfiguration;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class CirculationIndexesIntegrationTest {

    @Autowired private JdbcTemplate jdbcTemplate;

    @Autowired private TransactionTemplate transactionTemplate;

    @BeforeEach
    void setUp() {
        truncateCirculationTables();
    }

    @AfterEach
    void tearDown() {
        truncateCirculationTables();
    }

    private void truncateCirculationTables() {
        jdbcTemplate.execute(
                "TRUNCATE TABLE fines, book_issues, book_copies, members, books RESTART IDENTITY"
                        + " CASCADE");
    }

    @Test
    void shouldCreateAllCirculationCompositeIndexesViaFlywayV8() {
        Map<String, String> bookCopyIndexes = getTableIndexes("book_copies");
        assertThat(bookCopyIndexes)
                .containsKeys("idx_book_copies_book_id_id", "idx_book_copies_book_id_status_id");
        assertThat(bookCopyIndexes.get("idx_book_copies_book_id_id"))
                .contains("USING btree (book_id, id)");
        assertThat(bookCopyIndexes.get("idx_book_copies_book_id_status_id"))
                .contains("USING btree (book_id, status, id)");

        Map<String, String> fineIndexes = getTableIndexes("fines");
        assertThat(fineIndexes)
                .containsKeys(
                        "idx_fines_member_status_assessed_date",
                        "idx_fines_status_assessed_date",
                        "idx_fines_assessed_date");
        assertThat(fineIndexes.get("idx_fines_member_status_assessed_date"))
                .contains("USING btree (member_id, status, assessed_date DESC, id DESC)");
        assertThat(fineIndexes.get("idx_fines_status_assessed_date"))
                .contains("USING btree (status, assessed_date DESC, id DESC)");
        assertThat(fineIndexes.get("idx_fines_assessed_date"))
                .contains("USING btree (assessed_date DESC, id DESC)");

        Map<String, String> bookIssueIndexes = getTableIndexes("book_issues");
        assertThat(bookIssueIndexes).containsKey("idx_book_issues_overdue_lookup");
        assertThat(bookIssueIndexes.get("idx_book_issues_overdue_lookup"))
                .contains("USING btree (due_date)")
                .contains("WHERE (return_date IS NULL)");
    }

    @Test
    void shouldUseIndexScansInsteadOfSeqScansForAllHotCirculationQueries() {
        seedRepresentativeCirculationDataset();

        String bookCopiesByBookPlan =
                explainAnalyze(
                        "SELECT id, book_id, barcode, status, version FROM book_copies"
                                + " WHERE book_id = 42 ORDER BY id ASC");
        assertUsesIndexWithoutSeqScan(
                bookCopiesByBookPlan, "book_copies", "idx_book_copies_book_id");

        String bookCopiesInPlan =
                explainAnalyze(
                        "SELECT id, book_id, barcode, status, version FROM book_copies"
                                + " WHERE book_id IN (10, 20, 30, 40, 50)");
        assertUsesIndexWithoutSeqScan(bookCopiesInPlan, "book_copies", "idx_book_copies_book_id");

        String bookCopiesForUpdatePlan =
                explainAnalyze(
                        "SELECT id, book_id, barcode, status, version FROM book_copies"
                                + " WHERE book_id = 42 AND status = 'AVAILABLE'"
                                + " ORDER BY id ASC LIMIT 1 FOR UPDATE");
        assertUsesIndexWithoutSeqScan(
                bookCopiesForUpdatePlan, "book_copies", "idx_book_copies_book_id_status_id");

        String finesByMemberAndStatusPlan =
                explainAnalyze(
                        "SELECT id, member_id, status, assessed_date FROM fines"
                                + " WHERE member_id = 15 AND status = 'UNPAID'"
                                + " ORDER BY assessed_date DESC, id DESC LIMIT 20");
        assertUsesIndexWithoutSeqScan(
                finesByMemberAndStatusPlan, "fines", "idx_fines_member_status_assessed_date");

        String finesByStatusPlan =
                explainAnalyze(
                        "SELECT id, member_id, status, assessed_date FROM fines"
                                + " WHERE status = 'UNPAID'"
                                + " ORDER BY assessed_date DESC, id DESC LIMIT 20");
        assertUsesIndexWithoutSeqScan(finesByStatusPlan, "fines", "idx_fines_status_assessed_date");

        String finesUnfilteredSortedPlan =
                explainAnalyze(
                        "SELECT id, member_id, status, assessed_date FROM fines"
                                + " ORDER BY assessed_date DESC LIMIT 20");
        assertUsesIndexWithoutSeqScan(
                finesUnfilteredSortedPlan, "fines", "idx_fines_assessed_date");

        LocalDate today = LocalDate.of(2026, 9, 10);

        String overdueSpecPlan =
                explainAnalyze(
                        "SELECT id, book_id, member_id, due_date, issue_status FROM book_issues"
                                + " WHERE return_date IS NULL"
                                + "   AND issue_status <> 'RETURNED'"
                                + "   AND (issue_status = 'OVERDUE' OR due_date < ?)"
                                + " ORDER BY due_date ASC LIMIT 20",
                        Date.valueOf(today));
        assertUsesIndexWithoutSeqScan(
                overdueSpecPlan, "book_issues", "idx_book_issues_overdue_lookup");

        String markOverduePlan =
                transactionTemplate.execute(
                        status -> {
                            status.setRollbackOnly();
                            return explainAnalyze(
                                    "UPDATE book_issues SET issue_status = 'OVERDUE'"
                                            + " WHERE issue_status = 'ISSUED'"
                                            + "   AND return_date IS NULL"
                                            + "   AND due_date < ?",
                                    Date.valueOf(today));
                        });
        assertUsesIndexWithoutSeqScan(
                markOverduePlan, "book_issues", "idx_book_issues_overdue_lookup");
    }

    private void seedRepresentativeCirculationDataset() {
        jdbcTemplate.execute(
                """
                INSERT INTO books (id, title, author, isbn, category, status)
                SELECT g,
                       'Book Title ' || g,
                       'Author ' || g,
                       '9780000' || lpad(g::text, 6, '0'),
                       'PROGRAMMING',
                       'AVAILABLE'
                FROM generate_series(1, 500) AS g
                """);

        jdbcTemplate.execute(
                """
                INSERT INTO book_copies (id, book_id, barcode, status, version)
                SELECT g,
                       ((g - 1) % 500) + 1,
                       'BC-' || lpad(g::text, 6, '0'),
                       CASE WHEN g % 5 = 0 THEN 'ISSUED' ELSE 'AVAILABLE' END,
                       0
                FROM generate_series(1, 2500) AS g
                """);

        jdbcTemplate.execute(
                """
                INSERT INTO members (id, name, email, phone, membership_type, status)
                SELECT g,
                       'Member ' || g,
                       'member-' || g || '@library.test',
                       '900000' || lpad(g::text, 4, '0'),
                       'STUDENT',
                       'ACTIVE'
                FROM generate_series(1, 100) AS g
                """);

        // 3,000 returned historical loans (return_date IS NOT NULL)
        jdbcTemplate.execute(
                """
                INSERT INTO book_issues (
                    id, book_id, book_copy_id, member_id,
                    issue_date, due_date, return_date, issue_status,
                    overdue_days, fine_amount, fine_paid, renewal_count
                )
                SELECT g,
                       ((g - 1) % 500) + 1,
                       ((g - 1) % 2500) + 1,
                       ((g - 1) % 100) + 1,
                       DATE '2025-01-01' + ((g % 365)::int),
                       DATE '2025-01-15' + ((g % 365)::int),
                       DATE '2025-01-20' + ((g % 365)::int),
                       'RETURNED',
                       5,
                       25.00,
                       TRUE,
                       0
                FROM generate_series(1, 3000) AS g
                """);

        // 15 active loans (return_date IS NULL): 5 past-due ISSUED, 5 OVERDUE, 5 not-yet-due ISSUED
        jdbcTemplate.execute(
                """
                INSERT INTO book_issues (
                    id, book_id, book_copy_id, member_id,
                    issue_date, due_date, return_date, issue_status,
                    overdue_days, fine_amount, fine_paid, renewal_count
                )
                SELECT 3000 + g,
                       ((g - 1) % 500) + 1,
                       ((g - 1) % 2500) + 1,
                       ((g - 1) % 100) + 1,
                       DATE '2026-08-01',
                       CASE
                           WHEN g <= 5 THEN DATE '2026-08-15' + g
                           WHEN g <= 10 THEN DATE '2026-08-20' + g
                           ELSE DATE '2026-09-15' + g
                       END,
                       NULL,
                       CASE
                           WHEN g <= 5 THEN 'ISSUED'
                           WHEN g <= 10 THEN 'OVERDUE'
                           ELSE 'ISSUED'
                       END,
                       0,
                       0.00,
                       FALSE,
                       0
                FROM generate_series(1, 15) AS g
                """);

        // 3,000 fines distributed across members, statuses, and assessed dates
        jdbcTemplate.execute(
                """
                INSERT INTO fines (
                    id, book_issue_id, member_id, overdue_days,
                    amount, status, assessed_date, settled_date, waiver_reason
                )
                SELECT g,
                       g,
                       ((g - 1) % 100) + 1,
                       5,
                       25.00,
                       CASE
                           WHEN g % 3 = 0 THEN 'UNPAID'
                           WHEN g % 3 = 1 THEN 'PAID'
                           ELSE 'WAIVED'
                       END,
                       DATE '2025-01-20' + ((g % 365)::int),
                       CASE WHEN g % 3 = 0 THEN NULL ELSE DATE '2025-01-25' + ((g % 365)::int) END,
                       NULL
                FROM generate_series(1, 3000) AS g
                """);

        jdbcTemplate.execute("ANALYZE book_copies");
        jdbcTemplate.execute("ANALYZE fines");
        jdbcTemplate.execute("ANALYZE book_issues");
    }

    private Map<String, String> getTableIndexes(String tableName) {
        List<Map<String, Object>> rows =
                jdbcTemplate.queryForList(
                        """
                        SELECT indexname, indexdef
                        FROM pg_indexes
                        WHERE schemaname = 'public'
                          AND tablename = ?
                        """,
                        tableName);
        return rows.stream()
                .collect(
                        Collectors.toMap(
                                row -> (String) row.get("indexname"),
                                row -> (String) row.get("indexdef")));
    }

    private String explainAnalyze(String sql, Object... args) {
        List<String> lines =
                jdbcTemplate.query(
                        "EXPLAIN (ANALYZE, FORMAT TEXT) " + sql,
                        (rs, rowNum) -> rs.getString(1),
                        args);
        return String.join("\n", lines);
    }

    private void assertUsesIndexWithoutSeqScan(
            String plan, String tableName, String expectedIndexPrefix) {
        assertThat(plan)
                .as(
                        "Expected index scan using %s on %s, got plan:\n%s",
                        expectedIndexPrefix, tableName, plan)
                .doesNotContain("Seq Scan on " + tableName)
                .contains(expectedIndexPrefix);
    }
}
