package com.aman.LibraryManagementSystem.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.aman.LibraryManagementSystem.TestcontainersConfiguration;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookIssue;
import com.aman.LibraryManagementSystem.entity.Fine;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.FineStatus;
import com.aman.LibraryManagementSystem.enums.IssueStatus;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class FineRepositoryTest {

    @Autowired private FineRepository fineRepository;

    @Autowired private BookIssueRepository bookIssueRepository;

    @Autowired private BookRepository bookRepository;

    @Autowired private MemberRepository memberRepository;

    @Test
    void shouldSumRemainingUnpaidAmountAndCountUnpaidFinesByMemberId() {
        Book book =
                bookRepository.save(
                        new Book(
                                "Clean Architecture",
                                "Robert C. Martin",
                                "FINE-REPO-BOOK-001",
                                BookCategory.PROGRAMMING));

        Member member =
                memberRepository.save(
                        new Member(
                                "Fine Member",
                                "fine-member-repo@test.com",
                                "9876543230",
                                MembershipType.STUDENT));

        Member clearMember =
                memberRepository.save(
                        new Member(
                                "Clear Member",
                                "clear-member-repo@test.com",
                                "9876543231",
                                MembershipType.STUDENT));

        BookIssue issue1 =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                member,
                                LocalDate.of(2026, 8, 1),
                                LocalDate.of(2026, 8, 15),
                                LocalDate.of(2026, 8, 25),
                                IssueStatus.RETURNED));
        BookIssue issue2 =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                member,
                                LocalDate.of(2026, 8, 2),
                                LocalDate.of(2026, 8, 16),
                                LocalDate.of(2026, 8, 22),
                                IssueStatus.RETURNED));
        BookIssue issue3 =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                member,
                                LocalDate.of(2026, 8, 3),
                                LocalDate.of(2026, 8, 17),
                                LocalDate.of(2026, 8, 20),
                                IssueStatus.RETURNED));
        BookIssue issue4 =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                member,
                                LocalDate.of(2026, 8, 4),
                                LocalDate.of(2026, 8, 18),
                                LocalDate.of(2026, 8, 21),
                                IssueStatus.RETURNED));

        // Partially paid UNPAID fine: 15.00 - 4.50 = 10.50 remaining
        Fine partialFine =
                new Fine(
                        issue1,
                        member,
                        10L,
                        new BigDecimal("15.00"),
                        FineStatus.UNPAID,
                        LocalDate.of(2026, 8, 25));
        partialFine.setAmountPaid(new BigDecimal("4.50"));
        fineRepository.save(partialFine);

        // Fully unpaid UNPAID fine: 6.00 remaining
        fineRepository.save(
                new Fine(
                        issue2,
                        member,
                        6L,
                        new BigDecimal("6.00"),
                        FineStatus.UNPAID,
                        LocalDate.of(2026, 8, 22)));

        // Settled PAID fine (excluded)
        fineRepository.save(
                new Fine(
                        issue3,
                        member,
                        3L,
                        new BigDecimal("3.00"),
                        FineStatus.PAID,
                        LocalDate.of(2026, 8, 20)));

        // Settled WAIVED fine (excluded)
        fineRepository.save(
                new Fine(
                        issue4,
                        member,
                        3L,
                        new BigDecimal("3.00"),
                        FineStatus.WAIVED,
                        LocalDate.of(2026, 8, 21)));

        BigDecimal unpaidSum = fineRepository.sumUnpaidAmountByMemberId(member.getId());
        assertThat(unpaidSum).isEqualByComparingTo(new BigDecimal("16.50"));
        assertThat(fineRepository.countByMemberIdAndStatus(member.getId(), FineStatus.UNPAID))
                .isEqualTo(2L);

        BigDecimal clearSum = fineRepository.sumUnpaidAmountByMemberId(clearMember.getId());
        assertThat(clearSum).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(fineRepository.countByMemberIdAndStatus(clearMember.getId(), FineStatus.UNPAID))
                .isEqualTo(0L);
    }
}
