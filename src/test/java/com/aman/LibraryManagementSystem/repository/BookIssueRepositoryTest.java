package com.aman.LibraryManagementSystem.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.aman.LibraryManagementSystem.TestcontainersConfiguration;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookIssue;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.IssueStatus;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.repository.specification.BookIssueSpecifications;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class BookIssueRepositoryTest {

    @Autowired private BookIssueRepository bookIssueRepository;

    @Autowired private BookRepository bookRepository;

    @Autowired private MemberRepository memberRepository;

    @Autowired private EntityManager entityManager;

    @Test
    void shouldFindBookIssuesByBookIdOrderedByIssueDateDescending() {

        Book firstBook =
                bookRepository.save(
                        new Book(
                                "Clean Code",
                                "Robert C. Martin",
                                "ISSUE-BOOK-001",
                                BookCategory.PROGRAMMING));

        Book secondBook =
                bookRepository.save(
                        new Book(
                                "The Hobbit",
                                "J.R.R. Tolkien",
                                "ISSUE-BOOK-002",
                                BookCategory.FICTION));

        Member member =
                memberRepository.save(
                        new Member(
                                "Aman Kumar",
                                "aman-issue-001@test.com",
                                "9876543210",
                                MembershipType.STUDENT));

        BookIssue olderIssue =
                bookIssueRepository.save(
                        new BookIssue(
                                firstBook,
                                member,
                                LocalDate.of(2026, 8, 1),
                                LocalDate.of(2026, 8, 15),
                                null,
                                IssueStatus.ISSUED));

        BookIssue newerIssue =
                bookIssueRepository.save(
                        new BookIssue(
                                firstBook,
                                member,
                                LocalDate.of(2026, 8, 10),
                                LocalDate.of(2026, 8, 24),
                                null,
                                IssueStatus.ISSUED));

        bookIssueRepository.save(
                new BookIssue(
                        secondBook,
                        member,
                        LocalDate.of(2026, 8, 12),
                        LocalDate.of(2026, 8, 26),
                        null,
                        IssueStatus.ISSUED));

        Page<BookIssue> issues =
                bookIssueRepository.findByBookIdOrderByIssueDateDesc(
                        firstBook.getId(), PageRequest.of(0, 10));

        assertThat(issues.getContent())
                .hasSize(2)
                .extracting(BookIssue::getId)
                .containsExactly(newerIssue.getId(), olderIssue.getId());
        assertThat(issues.getTotalElements()).isEqualTo(2);
        assertThat(issues.getTotalPages()).isEqualTo(1);
        assertThat(issues.isFirst()).isTrue();
        assertThat(issues.isLast()).isTrue();

        Page<BookIssue> firstPage =
                bookIssueRepository.findByBookIdOrderByIssueDateDesc(
                        firstBook.getId(), PageRequest.of(0, 1));
        assertThat(firstPage.getContent())
                .extracting(BookIssue::getId)
                .containsExactly(newerIssue.getId());
        assertThat(firstPage.getTotalElements()).isEqualTo(2);
        assertThat(firstPage.getTotalPages()).isEqualTo(2);
        assertThat(firstPage.isFirst()).isTrue();
        assertThat(firstPage.isLast()).isFalse();

        Page<BookIssue> secondPage =
                bookIssueRepository.findByBookIdOrderByIssueDateDesc(
                        firstBook.getId(), PageRequest.of(1, 1));
        assertThat(secondPage.getContent())
                .extracting(BookIssue::getId)
                .containsExactly(olderIssue.getId());
        assertThat(secondPage.isFirst()).isFalse();
        assertThat(secondPage.isLast()).isTrue();
    }

    @Test
    void shouldFindBookIssuesByMemberIdOrderedByIssueDateDescending() {

        Book book =
                bookRepository.save(
                        new Book(
                                "Effective Java",
                                "Joshua Bloch",
                                "ISSUE-BOOK-003",
                                BookCategory.PROGRAMMING));

        Member firstMember =
                memberRepository.save(
                        new Member(
                                "First Member",
                                "first-member-issue@test.com",
                                "9876543211",
                                MembershipType.STUDENT));

        Member secondMember =
                memberRepository.save(
                        new Member(
                                "Second Member",
                                "second-member-issue@test.com",
                                "9876543212",
                                MembershipType.FACULTY));

        BookIssue olderIssue =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                firstMember,
                                LocalDate.of(2026, 8, 2),
                                LocalDate.of(2026, 8, 16),
                                null,
                                IssueStatus.ISSUED));

        BookIssue newerIssue =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                firstMember,
                                LocalDate.of(2026, 8, 11),
                                LocalDate.of(2026, 8, 25),
                                null,
                                IssueStatus.ISSUED));

        bookIssueRepository.save(
                new BookIssue(
                        book,
                        secondMember,
                        LocalDate.of(2026, 8, 13),
                        LocalDate.of(2026, 8, 27),
                        null,
                        IssueStatus.ISSUED));

        Page<BookIssue> issues =
                bookIssueRepository.findByMemberIdOrderByIssueDateDesc(
                        firstMember.getId(), PageRequest.of(0, 10));

        assertThat(issues.getContent())
                .hasSize(2)
                .extracting(BookIssue::getId)
                .containsExactly(newerIssue.getId(), olderIssue.getId());
        assertThat(issues.getTotalElements()).isEqualTo(2);
        assertThat(issues.getTotalPages()).isEqualTo(1);
        assertThat(issues.isFirst()).isTrue();
        assertThat(issues.isLast()).isTrue();

        Page<BookIssue> firstPage =
                bookIssueRepository.findByMemberIdOrderByIssueDateDesc(
                        firstMember.getId(), PageRequest.of(0, 1));
        assertThat(firstPage.getContent())
                .extracting(BookIssue::getId)
                .containsExactly(newerIssue.getId());
        assertThat(firstPage.getTotalPages()).isEqualTo(2);
        assertThat(firstPage.isFirst()).isTrue();
        assertThat(firstPage.isLast()).isFalse();

        Page<BookIssue> secondPage =
                bookIssueRepository.findByMemberIdOrderByIssueDateDesc(
                        firstMember.getId(), PageRequest.of(1, 1));
        assertThat(secondPage.getContent())
                .extracting(BookIssue::getId)
                .containsExactly(olderIssue.getId());
        assertThat(secondPage.isFirst()).isFalse();
        assertThat(secondPage.isLast()).isTrue();
    }

    @Test
    void shouldReturnEmptyListWhenBookHasNoIssues() {

        Book book =
                bookRepository.save(
                        new Book(
                                "No Issues Yet",
                                "Test Author",
                                "ISSUE-BOOK-004",
                                BookCategory.SCIENCE));

        Page<BookIssue> issues =
                bookIssueRepository.findByBookIdOrderByIssueDateDesc(
                        book.getId(), PageRequest.of(0, 10));

        assertThat(issues.getContent()).isEmpty();
        assertThat(issues.getTotalElements()).isZero();
    }

    @Test
    void shouldReturnEmptyListWhenMemberHasNoIssues() {

        Member member =
                memberRepository.save(
                        new Member(
                                "No Issue Member",
                                "no-issue-member@test.com",
                                "9876543213",
                                MembershipType.STAFF));

        Page<BookIssue> issues =
                bookIssueRepository.findByMemberIdOrderByIssueDateDesc(
                        member.getId(), PageRequest.of(0, 10));

        assertThat(issues.getContent()).isEmpty();
        assertThat(issues.getTotalElements()).isZero();
    }

    @Test
    void shouldCreateCompositeIndexesOnBookIssuesTable() {
        @SuppressWarnings("unchecked")
        List<Object[]> rows =
                entityManager
                        .createNativeQuery(
                                """
                SELECT indexname, indexdef
                FROM pg_indexes
                WHERE tablename = 'book_issues'
                """)
                        .getResultList();

        Map<String, String> indexes =
                rows.stream()
                        .collect(Collectors.toMap(row -> (String) row[0], row -> (String) row[1]));

        assertThat(indexes)
                .containsKeys(
                        "idx_book_issues_member_issue_date",
                        "idx_book_issues_book_issue_date",
                        "idx_book_issues_issue_date");
        assertThat(indexes.get("idx_book_issues_member_issue_date"))
                .contains("member_id", "issue_date DESC", "id DESC");
        assertThat(indexes.get("idx_book_issues_book_issue_date"))
                .contains("book_id", "issue_date DESC", "id DESC");
        assertThat(indexes.get("idx_book_issues_issue_date"))
                .contains("issue_date DESC", "id DESC");
    }

    @Test
    void shouldTraverseAllBookIssuesWithoutDuplicatesOrSkipsAcrossSameIssueDateTieBreakers() {
        Book book =
                bookRepository.save(
                        new Book(
                                "Designing Data-Intensive Applications",
                                "Martin Kleppmann",
                                "KEYSET-BOOK-001",
                                BookCategory.PROGRAMMING));
        Member member =
                memberRepository.save(
                        new Member(
                                "Keyset Member",
                                "keyset-all@test.com",
                                "9876543220",
                                MembershipType.STUDENT));

        LocalDate olderDate = LocalDate.of(2026, 8, 1);
        LocalDate sameDate = LocalDate.of(2026, 8, 10);
        LocalDate newestDate = LocalDate.of(2026, 8, 15);

        BookIssue i1 =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                member,
                                olderDate,
                                olderDate.plusDays(14),
                                null,
                                IssueStatus.ISSUED));
        BookIssue i2 =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                member,
                                sameDate,
                                sameDate.plusDays(14),
                                null,
                                IssueStatus.ISSUED));
        BookIssue i3 =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                member,
                                sameDate,
                                sameDate.plusDays(14),
                                null,
                                IssueStatus.ISSUED));
        BookIssue i4 =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                member,
                                sameDate,
                                sameDate.plusDays(14),
                                null,
                                IssueStatus.ISSUED));
        BookIssue i5 =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                member,
                                newestDate,
                                newestDate.plusDays(14),
                                null,
                                IssueStatus.ISSUED));

        List<Long> traversedIds = new ArrayList<>();
        int pageSize = 2;
        List<BookIssue> batch = bookIssueRepository.findFirstPage(PageRequest.of(0, pageSize + 1));

        while (!batch.isEmpty()) {
            boolean hasNext = batch.size() > pageSize;
            List<BookIssue> slice = hasNext ? batch.subList(0, pageSize) : batch;
            slice.forEach(item -> traversedIds.add(item.getId()));
            if (!hasNext) {
                break;
            }
            BookIssue last = slice.get(slice.size() - 1);
            batch =
                    bookIssueRepository.findNextPage(
                            last.getIssueDate(), last.getId(), PageRequest.of(0, pageSize + 1));
        }

        assertThat(traversedIds)
                .containsExactly(i5.getId(), i4.getId(), i3.getId(), i2.getId(), i1.getId());
    }

    @Test
    void shouldTraverseMemberAndBookHistoryWithSameIssueDateTieBreakers() {
        Book bookA =
                bookRepository.save(
                        new Book("Book A", "Author A", "KEYSET-BOOK-A", BookCategory.PROGRAMMING));
        Book bookB =
                bookRepository.save(
                        new Book("Book B", "Author B", "KEYSET-BOOK-B", BookCategory.SCIENCE));
        Member memberA =
                memberRepository.save(
                        new Member(
                                "Member A",
                                "keyset-member-a@test.com",
                                "9876543221",
                                MembershipType.STUDENT));
        Member memberB =
                memberRepository.save(
                        new Member(
                                "Member B",
                                "keyset-member-b@test.com",
                                "9876543222",
                                MembershipType.FACULTY));

        LocalDate d1 = LocalDate.of(2026, 8, 5);
        LocalDate d2 = LocalDate.of(2026, 8, 12);

        BookIssue ma1 =
                bookIssueRepository.save(
                        new BookIssue(
                                bookA, memberA, d1, d1.plusDays(14), null, IssueStatus.RETURNED));
        BookIssue ma2 =
                bookIssueRepository.save(
                        new BookIssue(
                                bookA, memberA, d2, d2.plusDays(14), null, IssueStatus.RETURNED));
        BookIssue ma3 =
                bookIssueRepository.save(
                        new BookIssue(
                                bookB, memberA, d2, d2.plusDays(14), null, IssueStatus.ISSUED));
        bookIssueRepository.save(
                new BookIssue(bookA, memberB, d2, d2.plusDays(14), null, IssueStatus.ISSUED));

        List<BookIssue> memberPage1 =
                bookIssueRepository.findMemberHistoryFirstPage(
                        memberA.getId(), PageRequest.of(0, 3));
        assertThat(memberPage1).hasSize(3);
        BookIssue memberCursor = memberPage1.get(1);
        List<BookIssue> memberPage2 =
                bookIssueRepository.findMemberHistoryNextPage(
                        memberA.getId(),
                        memberCursor.getIssueDate(),
                        memberCursor.getId(),
                        PageRequest.of(0, 3));
        assertThat(memberPage1.subList(0, 2))
                .extracting(BookIssue::getId)
                .containsExactly(ma3.getId(), ma2.getId());
        assertThat(memberPage2).extracting(BookIssue::getId).containsExactly(ma1.getId());

        List<BookIssue> bookPage1 =
                bookIssueRepository.findBookHistoryFirstPage(bookA.getId(), PageRequest.of(0, 2));
        assertThat(bookPage1).hasSize(2);
        BookIssue bookCursor = bookPage1.get(0);
        List<BookIssue> bookPage2 =
                bookIssueRepository.findBookHistoryNextPage(
                        bookA.getId(),
                        bookCursor.getIssueDate(),
                        bookCursor.getId(),
                        PageRequest.of(0, 3));
        assertThat(bookPage2)
                .extracting(BookIssue::getId)
                .containsExactly(ma2.getId(), ma1.getId());
    }

    @Test
    void shouldFindOnlyActiveOverdueBookIssuesPaginatedOrderedByDueDateAsc() {

        Book book =
                bookRepository.save(
                        new Book(
                                "Domain-Driven Design",
                                "Eric Evans",
                                "ISSUE-BOOK-005",
                                BookCategory.PROGRAMMING));

        Member member =
                memberRepository.save(
                        new Member(
                                "Overdue Member",
                                "overdue-member@test.com",
                                "9876543214",
                                MembershipType.STUDENT));

        LocalDate today = LocalDate.of(2026, 9, 10);

        BookIssue oldestOverdue =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                member,
                                LocalDate.of(2026, 8, 1),
                                LocalDate.of(2026, 8, 15),
                                null,
                                IssueStatus.ISSUED));

        BookIssue recentOverdue =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                member,
                                LocalDate.of(2026, 8, 20),
                                LocalDate.of(2026, 9, 3),
                                null,
                                IssueStatus.ISSUED));

        // Due today (not overdue)
        bookIssueRepository.save(
                new BookIssue(
                        book, member, LocalDate.of(2026, 8, 27), today, null, IssueStatus.ISSUED));

        // Already returned (not active)
        bookIssueRepository.save(
                new BookIssue(
                        book,
                        member,
                        LocalDate.of(2026, 7, 1),
                        LocalDate.of(2026, 7, 15),
                        LocalDate.of(2026, 7, 20),
                        IssueStatus.RETURNED));

        Page<BookIssue> overduePage =
                bookIssueRepository.findByReturnDateIsNullAndDueDateBefore(
                        today, PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "dueDate")));

        assertThat(overduePage.getContent())
                .extracting(BookIssue::getId)
                .containsExactly(oldestOverdue.getId(), recentOverdue.getId());
    }

    @Test
    void shouldMarkOnlyActivePastDueIssuedLoansAsOverdue() {
        Book book =
                bookRepository.save(
                        new Book(
                                "Refactoring",
                                "Martin Fowler",
                                "ISSUE-BOOK-006",
                                BookCategory.PROGRAMMING));

        Member member =
                memberRepository.save(
                        new Member(
                                "Scheduler Member",
                                "scheduler-member@test.com",
                                "9876543215",
                                MembershipType.STUDENT));

        LocalDate today = LocalDate.of(2026, 9, 10);

        BookIssue pastDueActive =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                member,
                                LocalDate.of(2026, 8, 1),
                                LocalDate.of(2026, 8, 15),
                                null,
                                IssueStatus.ISSUED));

        BookIssue alreadyOverdue =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                member,
                                LocalDate.of(2026, 8, 5),
                                LocalDate.of(2026, 8, 19),
                                null,
                                IssueStatus.OVERDUE));

        BookIssue dueTodayActive =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                member,
                                LocalDate.of(2026, 8, 27),
                                today,
                                null,
                                IssueStatus.ISSUED));

        BookIssue futureDueActive =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                member,
                                LocalDate.of(2026, 9, 5),
                                LocalDate.of(2026, 9, 19),
                                null,
                                IssueStatus.ISSUED));

        BookIssue returnedPastDue =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                member,
                                LocalDate.of(2026, 7, 1),
                                LocalDate.of(2026, 7, 15),
                                LocalDate.of(2026, 7, 20),
                                IssueStatus.RETURNED));

        int updated =
                bookIssueRepository.markOverdueIssues(
                        IssueStatus.ISSUED, IssueStatus.OVERDUE, today);

        assertThat(updated).isEqualTo(1);
        assertThat(
                        bookIssueRepository
                                .findById(pastDueActive.getId())
                                .orElseThrow()
                                .getIssueStatus())
                .isEqualTo(IssueStatus.OVERDUE);
        assertThat(
                        bookIssueRepository
                                .findById(alreadyOverdue.getId())
                                .orElseThrow()
                                .getIssueStatus())
                .isEqualTo(IssueStatus.OVERDUE);
        assertThat(
                        bookIssueRepository
                                .findById(dueTodayActive.getId())
                                .orElseThrow()
                                .getIssueStatus())
                .isEqualTo(IssueStatus.ISSUED);
        assertThat(
                        bookIssueRepository
                                .findById(futureDueActive.getId())
                                .orElseThrow()
                                .getIssueStatus())
                .isEqualTo(IssueStatus.ISSUED);
        assertThat(
                        bookIssueRepository
                                .findById(returnedPastDue.getId())
                                .orElseThrow()
                                .getIssueStatus())
                .isEqualTo(IssueStatus.RETURNED);

        int secondRunUpdated =
                bookIssueRepository.markOverdueIssues(
                        IssueStatus.ISSUED, IssueStatus.OVERDUE, today);
        assertThat(secondRunUpdated).isZero();
    }

    @Test
    void shouldMatchExactActiveOverdueLoansWithIsOverdueOnlySpecification() {
        Book book =
                bookRepository.save(
                        new Book(
                                "Clean Architecture",
                                "Robert C. Martin",
                                "ISSUE-BOOK-007",
                                BookCategory.PROGRAMMING));

        Member member =
                memberRepository.save(
                        new Member(
                                "Overdue Spec Member",
                                "overdue-spec-member@test.com",
                                "9876543216",
                                MembershipType.FACULTY));

        LocalDate today = LocalDate.of(2026, 9, 10);

        BookIssue activeOverdueStatus =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                member,
                                LocalDate.of(2026, 8, 1),
                                LocalDate.of(2026, 8, 15),
                                null,
                                IssueStatus.OVERDUE));

        BookIssue activePastDueIssued =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                member,
                                LocalDate.of(2026, 8, 20),
                                LocalDate.of(2026, 9, 3),
                                null,
                                IssueStatus.ISSUED));

        // Due today (not overdue)
        bookIssueRepository.save(
                new BookIssue(
                        book, member, LocalDate.of(2026, 8, 27), today, null, IssueStatus.ISSUED));

        // Returned loan with past due date (must be excluded)
        bookIssueRepository.save(
                new BookIssue(
                        book,
                        member,
                        LocalDate.of(2026, 7, 1),
                        LocalDate.of(2026, 7, 15),
                        LocalDate.of(2026, 7, 18),
                        IssueStatus.RETURNED));

        Page<BookIssue> result =
                bookIssueRepository.findAll(
                        BookIssueSpecifications.isOverdueOnly(Boolean.TRUE, today),
                        PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "dueDate")));

        assertThat(result.getContent())
                .extracting(BookIssue::getId)
                .containsExactly(activeOverdueStatus.getId(), activePastDueIssued.getId());
        assertThat(result.getTotalElements()).isEqualTo(2);
    }
}
