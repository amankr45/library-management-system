package com.aman.LibraryManagementSystem.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aman.LibraryManagementSystem.TestcontainersConfiguration;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.entity.BookIssue;
import com.aman.LibraryManagementSystem.entity.Fine;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.enums.FineStatus;
import com.aman.LibraryManagementSystem.enums.IssueStatus;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.enums.Role;
import com.aman.LibraryManagementSystem.repository.BookCopyRepository;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import com.aman.LibraryManagementSystem.repository.FineRepository;
import com.aman.LibraryManagementSystem.repository.MemberRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class FineCirculationIntegrationTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private BookRepository bookRepository;

    @Autowired private BookCopyRepository bookCopyRepository;

    @Autowired private BookIssueRepository bookIssueRepository;

    @Autowired private FineRepository fineRepository;

    @Autowired private MemberRepository memberRepository;

    private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor librarianJwt() {
        return jwt().jwt(builder -> builder.claim("role", Role.LIBRARIAN.name()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + Role.LIBRARIAN.name()));
    }

    @BeforeEach
    void cleanDatabase() {
        fineRepository.deleteAll();
        bookIssueRepository.deleteAll();
        bookCopyRepository.deleteAll();
        bookRepository.deleteAll();
        memberRepository.deleteAll();
    }

    @Test
    void shouldBlockCirculationUntilPartialPaymentLowersBalanceAndSyncFinePaidOnFullSettlement()
            throws Exception {
        Book book =
                bookRepository.save(
                        new Book(
                                "Effective Java",
                                "Joshua Bloch",
                                "FINE-INT-001",
                                BookCategory.PROGRAMMING));
        BookCopy copy1 =
                bookCopyRepository.save(
                        new BookCopy(book, "FINE-INT-001-C1", BookStatus.AVAILABLE));
        BookCopy copy2 =
                bookCopyRepository.save(new BookCopy(book, "FINE-INT-001-C2", BookStatus.ISSUED));

        Member member =
                memberRepository.save(
                        new Member(
                                "Patron One",
                                "patron-one-int@test.com",
                                "9876543290",
                                MembershipType.STUDENT));

        // Returned issue with $15.00 unpaid fine (threshold is $10.00)
        BookIssue finedIssue =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                copy1,
                                member,
                                LocalDate.now().minusDays(30),
                                LocalDate.now().minusDays(16),
                                LocalDate.now().minusDays(1),
                                IssueStatus.RETURNED));
        finedIssue.setFineAmount(new BigDecimal("15.00"));
        finedIssue.setFinePaid(false);
        finedIssue = bookIssueRepository.save(finedIssue);

        Fine fine =
                fineRepository.save(
                        new Fine(
                                finedIssue,
                                member,
                                15L,
                                new BigDecimal("15.00"),
                                FineStatus.UNPAID,
                                LocalDate.now().minusDays(1)));

        // Active non-overdue loan for renewal test
        BookIssue activeIssue =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                copy2,
                                member,
                                LocalDate.now().minusDays(2),
                                LocalDate.now().plusDays(12),
                                null,
                                IssueStatus.ISSUED));

        // 1. Balance summary shows blocked
        mockMvc.perform(get("/members/{id}/balance", member.getId()).with(librarianJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberId").value(member.getId()))
                .andExpect(jsonPath("$.unpaidBalance").value(15.00))
                .andExpect(jsonPath("$.unpaidFineCount").value(1))
                .andExpect(jsonPath("$.overdueLoanCount").value(0))
                .andExpect(jsonPath("$.maxUnpaidBalance").value(10.00))
                .andExpect(jsonPath("$.checkoutBlocked").value(true));

        // 2. Checkout and renewal are blocked (409 Conflict)
        mockMvc.perform(
                        post("/book-issues")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        String.format(
                                                "{\"bookId\": %d, \"memberId\": %d}",
                                                book.getId(), member.getId())))
                .andExpect(status().isConflict());

        mockMvc.perform(
                        put("/book-issues/{issueId}/renew", activeIssue.getId())
                                .with(librarianJwt()))
                .andExpect(status().isConflict());

        // 3. Apply partial payment of $5.00 -> remaining balance drops to $10.00 (== threshold)
        mockMvc.perform(
                        post("/fines/{fineId}/payments", fine.getId())
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"amount\": 5.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(15.00))
                .andExpect(jsonPath("$.amountPaid").value(5.00))
                .andExpect(jsonPath("$.remainingAmount").value(10.00))
                .andExpect(jsonPath("$.status").value("UNPAID"));

        assertThat(bookIssueRepository.findById(finedIssue.getId()).orElseThrow().isFinePaid())
                .isFalse();

        // 4. Balance summary now shows unblocked, and checkout + renewal succeed
        mockMvc.perform(get("/members/{id}/balance", member.getId()).with(librarianJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unpaidBalance").value(10.00))
                .andExpect(jsonPath("$.checkoutBlocked").value(false));

        mockMvc.perform(
                        put("/book-issues/{issueId}/renew", activeIssue.getId())
                                .with(librarianJwt()))
                .andExpect(status().isOk());

        mockMvc.perform(
                        post("/book-issues")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        String.format(
                                                "{\"bookId\": %d, \"memberId\": %d}",
                                                book.getId(), member.getId())))
                .andExpect(status().isCreated());

        // 5. Overpaying ($10.01) is rejected with 400
        mockMvc.perform(
                        post("/fines/{fineId}/payments", fine.getId())
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"amount\": 10.01}"))
                .andExpect(status().isBadRequest());

        // 6. Final partial payment ($10.00) settles fine and updates book_issues.fine_paid = true
        mockMvc.perform(
                        post("/fines/{fineId}/payments", fine.getId())
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"amount\": 10.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amountPaid").value(15.00))
                .andExpect(jsonPath("$.remainingAmount").value(0.00))
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.settledDate").isNotEmpty());

        assertThat(bookIssueRepository.findById(finedIssue.getId()).orElseThrow().isFinePaid())
                .isTrue();
    }

    @Test
    void shouldBlockCirculationWhenMemberHasOverdueLoanAndSyncFinePaidOnPutPay() throws Exception {
        Book book =
                bookRepository.save(
                        new Book(
                                "Java Concurrency in Practice",
                                "Brian Goetz",
                                "FINE-INT-002",
                                BookCategory.PROGRAMMING));
        bookCopyRepository.save(new BookCopy(book, "FINE-INT-002-C1", BookStatus.AVAILABLE));
        BookCopy overdueCopy =
                bookCopyRepository.save(new BookCopy(book, "FINE-INT-002-C2", BookStatus.ISSUED));

        Member member =
                memberRepository.save(
                        new Member(
                                "Patron Two",
                                "patron-two-int@test.com",
                                "9876543291",
                                MembershipType.STUDENT));

        // Active overdue loan
        bookIssueRepository.save(
                new BookIssue(
                        book,
                        overdueCopy,
                        member,
                        LocalDate.now().minusDays(20),
                        LocalDate.now().minusDays(3),
                        null,
                        IssueStatus.ISSUED));

        // Balance reports overdueLoanCount = 1 and checkoutBlocked = true
        mockMvc.perform(get("/members/{id}/balance", member.getId()).with(librarianJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unpaidBalance").value(0.00))
                .andExpect(jsonPath("$.overdueLoanCount").value(1))
                .andExpect(jsonPath("$.checkoutBlocked").value(true));

        // Checkout blocked due to overdue loan
        mockMvc.perform(
                        post("/book-issues")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        String.format(
                                                "{\"bookId\": %d, \"memberId\": %d}",
                                                book.getId(), member.getId())))
                .andExpect(status().isConflict());

        // Backward-compatible PUT /fines/{fineId}/pay also syncs book_issues.fine_paid = true
        BookIssue returnedIssue =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                overdueCopy,
                                member,
                                LocalDate.now().minusDays(40),
                                LocalDate.now().minusDays(25),
                                LocalDate.now().minusDays(20),
                                IssueStatus.RETURNED));
        Fine fine =
                fineRepository.save(
                        new Fine(
                                returnedIssue,
                                member,
                                5L,
                                new BigDecimal("5.00"),
                                FineStatus.UNPAID,
                                LocalDate.now().minusDays(20)));

        mockMvc.perform(put("/fines/{fineId}/pay", fine.getId()).with(librarianJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.amountPaid").value(5.00))
                .andExpect(jsonPath("$.remainingAmount").value(0.00));

        assertThat(bookIssueRepository.findById(returnedIssue.getId()).orElseThrow().isFinePaid())
                .isTrue();

        // Unknown member balance returns 404
        mockMvc.perform(get("/members/{id}/balance", 999999L).with(librarianJwt()))
                .andExpect(status().isNotFound());
    }
}
