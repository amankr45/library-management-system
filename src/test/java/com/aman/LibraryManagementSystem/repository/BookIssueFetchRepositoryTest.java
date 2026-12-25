package com.aman.LibraryManagementSystem.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.aman.LibraryManagementSystem.TestcontainersConfiguration;
import com.aman.LibraryManagementSystem.dto.response.BookIssueResponse;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.entity.BookIssue;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.enums.IssueStatus;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.mapper.BookIssueMapper;
import com.aman.LibraryManagementSystem.repository.specification.BookIssueSpecifications;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.time.LocalDate;
import java.util.List;
import org.hibernate.Hibernate;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.context.TestPropertySource;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class BookIssueFetchRepositoryTest {

    private static final int COPY_LINKED_ISSUE_COUNT = 25;
    private static final int TOTAL_ISSUE_COUNT = COPY_LINKED_ISSUE_COUNT + 1;

    @Autowired private BookIssueRepository bookIssueRepository;

    @Autowired private BookCopyRepository bookCopyRepository;

    @Autowired private BookRepository bookRepository;

    @Autowired private MemberRepository memberRepository;

    @Autowired private EntityManager entityManager;

    @Autowired private EntityManagerFactory entityManagerFactory;

    private final BookIssueMapper bookIssueMapper = new BookIssueMapper();

    private Book book;
    private Member member;
    private Statistics statistics;
    private LocalDate baseDate;

    @BeforeEach
    void setUp() {
        statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);

        book =
                bookRepository.save(
                        new Book(
                                "Clean Architecture",
                                "Robert C. Martin",
                                "FETCH-BOOK-001",
                                BookCategory.PROGRAMMING));

        member =
                memberRepository.save(
                        new Member(
                                "Fetch Test Member",
                                "fetch-test-member@test.com",
                                "9876543299",
                                MembershipType.STUDENT));

        baseDate = LocalDate.of(2026, 8, 1);

        // Legacy issue with null bookCopy (oldest so it appears on the last page / tail)
        bookIssueRepository.save(
                new BookIssue(
                        book,
                        null,
                        member,
                        baseDate.minusDays(1),
                        baseDate.plusDays(5),
                        null,
                        IssueStatus.ISSUED));

        // 25 issues each linked to a distinct BookCopy
        for (int i = 0; i < COPY_LINKED_ISSUE_COUNT; i++) {
            BookCopy copy =
                    bookCopyRepository.save(
                            new BookCopy(
                                    book,
                                    String.format("FETCH-BC-%03d", i + 1),
                                    BookStatus.ISSUED));
            LocalDate issueDate = baseDate.plusDays(i);
            bookIssueRepository.save(
                    new BookIssue(
                            book,
                            copy,
                            member,
                            issueDate,
                            issueDate.plusDays(5),
                            null,
                            IssueStatus.ISSUED));
        }

        flushAndClear();
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
        statistics.clear();
    }

    private List<BookIssueResponse> mapAll(List<BookIssue> issues) {
        return issues.stream().map(bookIssueMapper::toResponse).toList();
    }

    private void assertCopyFetchedAndOtherAssociationsLazy(List<BookIssue> issues) {
        for (BookIssue issue : issues) {
            if (issue.getBookCopy() != null) {
                assertThat(Hibernate.isInitialized(issue.getBookCopy())).isTrue();
            }
            assertThat(Hibernate.isInitialized(issue.getBook())).isFalse();
            assertThat(Hibernate.isInitialized(issue.getMember())).isFalse();
        }
    }

    @Test
    void shouldEagerlyFetchBookCopyInFindAllPageableWithConstantQueries() {
        Page<BookIssue> page =
                bookIssueRepository.findAll(
                        PageRequest.of(
                                0, COPY_LINKED_ISSUE_COUNT, Sort.by("issueDate").descending()));
        List<BookIssueResponse> responses = mapAll(page.getContent());
        long statementCount = statistics.getPrepareStatementCount();

        assertThat(page.getTotalElements()).isEqualTo(TOTAL_ISSUE_COUNT);
        assertThat(page.getTotalPages()).isEqualTo(2);
        assertThat(responses).hasSize(COPY_LINKED_ISSUE_COUNT);
        assertThat(responses)
                .extracting(BookIssueResponse::getCopyBarcode)
                .doesNotContainNull()
                .hasSize(COPY_LINKED_ISSUE_COUNT);
        assertThat(statementCount)
                .as("findAll(Pageable) prepareStatementCount (1 data + 1 count)")
                .isEqualTo(2L);
        assertCopyFetchedAndOtherAssociationsLazy(page.getContent());
    }

    @Test
    void shouldEagerlyFetchBookCopyInFindAllSpecificationPageableWithConstantQueries() {
        LocalDate referenceDate = baseDate.plusDays(100);
        Specification<BookIssue> spec =
                Specification.allOf(
                        BookIssueSpecifications.hasStatus(IssueStatus.ISSUED),
                        BookIssueSpecifications.hasMemberId(member.getId()),
                        BookIssueSpecifications.hasBookId(book.getId()),
                        BookIssueSpecifications.isOverdueOnly(Boolean.TRUE, referenceDate));

        Page<BookIssue> page =
                bookIssueRepository.findAll(
                        spec,
                        PageRequest.of(0, COPY_LINKED_ISSUE_COUNT, Sort.by("dueDate").ascending()));
        List<BookIssueResponse> responses = mapAll(page.getContent());
        long statementCount = statistics.getPrepareStatementCount();

        assertThat(page.getTotalElements()).isEqualTo(TOTAL_ISSUE_COUNT);
        assertThat(page.getTotalPages()).isEqualTo(2);
        assertThat(responses).hasSize(COPY_LINKED_ISSUE_COUNT);
        // Oldest row (index 0 by dueDate ASC) has null bookCopy
        assertThat(responses.get(0).getCopyId()).isNull();
        assertThat(responses.get(0).getCopyBarcode()).isNull();
        assertThat(responses.subList(1, responses.size()))
                .extracting(BookIssueResponse::getCopyBarcode)
                .doesNotContainNull();
        assertThat(statementCount)
                .as("findAll(Specification, Pageable) prepareStatementCount (1 data + 1 count)")
                .isEqualTo(2L);
        assertCopyFetchedAndOtherAssociationsLazy(page.getContent());
    }

    @Test
    void shouldEagerlyFetchBookCopyInDerivedOffsetQueriesWithConstantQueries() {
        // 1. findByBookIdOrderByIssueDateDesc
        Page<BookIssue> byBook =
                bookIssueRepository.findByBookIdOrderByIssueDateDesc(
                        book.getId(), PageRequest.of(0, COPY_LINKED_ISSUE_COUNT));
        List<BookIssueResponse> byBookResponses = mapAll(byBook.getContent());
        long byBookStatements = statistics.getPrepareStatementCount();

        assertThat(byBook.getTotalElements()).isEqualTo(TOTAL_ISSUE_COUNT);
        assertThat(byBookResponses)
                .extracting(BookIssueResponse::getCopyBarcode)
                .doesNotContainNull();
        assertThat(byBookStatements)
                .as("findByBookIdOrderByIssueDateDesc prepareStatementCount")
                .isEqualTo(2L);
        assertCopyFetchedAndOtherAssociationsLazy(byBook.getContent());

        // 2. findByMemberIdOrderByIssueDateDesc
        flushAndClear();
        Page<BookIssue> byMember =
                bookIssueRepository.findByMemberIdOrderByIssueDateDesc(
                        member.getId(), PageRequest.of(0, COPY_LINKED_ISSUE_COUNT));
        List<BookIssueResponse> byMemberResponses = mapAll(byMember.getContent());
        long byMemberStatements = statistics.getPrepareStatementCount();

        assertThat(byMember.getTotalElements()).isEqualTo(TOTAL_ISSUE_COUNT);
        assertThat(byMemberResponses)
                .extracting(BookIssueResponse::getCopyBarcode)
                .doesNotContainNull();
        assertThat(byMemberStatements)
                .as("findByMemberIdOrderByIssueDateDesc prepareStatementCount")
                .isEqualTo(2L);
        assertCopyFetchedAndOtherAssociationsLazy(byMember.getContent());

        // 3. findByReturnDateIsNullAndDueDateBefore
        flushAndClear();
        LocalDate referenceDate = baseDate.plusDays(100);
        Page<BookIssue> overdue =
                bookIssueRepository.findByReturnDateIsNullAndDueDateBefore(
                        referenceDate,
                        PageRequest.of(0, COPY_LINKED_ISSUE_COUNT, Sort.by("dueDate").ascending()));
        List<BookIssueResponse> overdueResponses = mapAll(overdue.getContent());
        long overdueStatements = statistics.getPrepareStatementCount();

        assertThat(overdue.getTotalElements()).isEqualTo(TOTAL_ISSUE_COUNT);
        assertThat(overdueResponses.get(0).getCopyId()).isNull();
        assertThat(overdueResponses.get(0).getCopyBarcode()).isNull();
        assertThat(overdueStatements)
                .as("findByReturnDateIsNullAndDueDateBefore prepareStatementCount")
                .isEqualTo(2L);
        assertCopyFetchedAndOtherAssociationsLazy(overdue.getContent());
    }

    @Test
    void shouldEagerlyFetchBookCopyInAllCursorQueriesWithSingleSelect() {
        // 1. findFirstPage (includes all 26 rows: 25 copy-linked + 1 null-copy)
        List<BookIssue> firstPage =
                bookIssueRepository.findFirstPage(PageRequest.of(0, TOTAL_ISSUE_COUNT));
        List<BookIssueResponse> firstPageResponses = mapAll(firstPage);
        long firstPageStatements = statistics.getPrepareStatementCount();

        assertThat(firstPageResponses).hasSize(TOTAL_ISSUE_COUNT);
        assertThat(firstPageResponses.get(TOTAL_ISSUE_COUNT - 1).getCopyId()).isNull();
        assertThat(firstPageResponses.get(TOTAL_ISSUE_COUNT - 1).getCopyBarcode()).isNull();
        assertThat(firstPageStatements).as("findFirstPage prepareStatementCount").isEqualTo(1L);
        assertCopyFetchedAndOtherAssociationsLazy(firstPage);

        BookIssue cursor = firstPage.get(0);

        // 2. findNextPage (remaining 25 rows: 24 copy-linked + 1 null-copy)
        flushAndClear();
        List<BookIssue> nextPage =
                bookIssueRepository.findNextPage(
                        cursor.getIssueDate(),
                        cursor.getId(),
                        PageRequest.of(0, COPY_LINKED_ISSUE_COUNT));
        List<BookIssueResponse> nextPageResponses = mapAll(nextPage);
        long nextPageStatements = statistics.getPrepareStatementCount();

        assertThat(nextPageResponses).hasSize(COPY_LINKED_ISSUE_COUNT);
        assertThat(nextPageResponses.get(COPY_LINKED_ISSUE_COUNT - 1).getCopyId()).isNull();
        assertThat(nextPageResponses.get(COPY_LINKED_ISSUE_COUNT - 1).getCopyBarcode()).isNull();
        assertThat(nextPageStatements).as("findNextPage prepareStatementCount").isEqualTo(1L);
        assertCopyFetchedAndOtherAssociationsLazy(nextPage);

        // 3. findMemberHistoryFirstPage
        flushAndClear();
        List<BookIssue> memberFirst =
                bookIssueRepository.findMemberHistoryFirstPage(
                        member.getId(), PageRequest.of(0, TOTAL_ISSUE_COUNT));
        List<BookIssueResponse> memberFirstResponses = mapAll(memberFirst);
        long memberFirstStatements = statistics.getPrepareStatementCount();

        assertThat(memberFirstResponses).hasSize(TOTAL_ISSUE_COUNT);
        assertThat(memberFirstStatements)
                .as("findMemberHistoryFirstPage prepareStatementCount")
                .isEqualTo(1L);
        assertCopyFetchedAndOtherAssociationsLazy(memberFirst);

        // 4. findMemberHistoryNextPage
        flushAndClear();
        List<BookIssue> memberNext =
                bookIssueRepository.findMemberHistoryNextPage(
                        member.getId(),
                        cursor.getIssueDate(),
                        cursor.getId(),
                        PageRequest.of(0, COPY_LINKED_ISSUE_COUNT));
        List<BookIssueResponse> memberNextResponses = mapAll(memberNext);
        long memberNextStatements = statistics.getPrepareStatementCount();

        assertThat(memberNextResponses).hasSize(COPY_LINKED_ISSUE_COUNT);
        assertThat(memberNextStatements)
                .as("findMemberHistoryNextPage prepareStatementCount")
                .isEqualTo(1L);
        assertCopyFetchedAndOtherAssociationsLazy(memberNext);

        // 5. findBookHistoryFirstPage
        flushAndClear();
        List<BookIssue> bookFirst =
                bookIssueRepository.findBookHistoryFirstPage(
                        book.getId(), PageRequest.of(0, TOTAL_ISSUE_COUNT));
        List<BookIssueResponse> bookFirstResponses = mapAll(bookFirst);
        long bookFirstStatements = statistics.getPrepareStatementCount();

        assertThat(bookFirstResponses).hasSize(TOTAL_ISSUE_COUNT);
        assertThat(bookFirstStatements)
                .as("findBookHistoryFirstPage prepareStatementCount")
                .isEqualTo(1L);
        assertCopyFetchedAndOtherAssociationsLazy(bookFirst);

        // 6. findBookHistoryNextPage
        flushAndClear();
        List<BookIssue> bookNext =
                bookIssueRepository.findBookHistoryNextPage(
                        book.getId(),
                        cursor.getIssueDate(),
                        cursor.getId(),
                        PageRequest.of(0, COPY_LINKED_ISSUE_COUNT));
        List<BookIssueResponse> bookNextResponses = mapAll(bookNext);
        long bookNextStatements = statistics.getPrepareStatementCount();

        assertThat(bookNextResponses).hasSize(COPY_LINKED_ISSUE_COUNT);
        assertThat(bookNextStatements)
                .as("findBookHistoryNextPage prepareStatementCount")
                .isEqualTo(1L);
        assertCopyFetchedAndOtherAssociationsLazy(bookNext);
    }

    @Test
    void shouldIncludeNullBookCopyRowsInOffsetPaginationWithNullCopyFields() {
        Page<BookIssue> secondPage =
                bookIssueRepository.findAll(
                        PageRequest.of(
                                1, COPY_LINKED_ISSUE_COUNT, Sort.by("issueDate").descending()));
        List<BookIssueResponse> responses = mapAll(secondPage.getContent());

        assertThat(secondPage.getTotalElements()).isEqualTo(TOTAL_ISSUE_COUNT);
        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).getCopyId()).isNull();
        assertThat(responses.get(0).getCopyBarcode()).isNull();
    }
}
