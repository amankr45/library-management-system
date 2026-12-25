package com.aman.LibraryManagementSystem.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aman.LibraryManagementSystem.TestcontainersConfiguration;
import com.aman.LibraryManagementSystem.dto.request.BarcodeCheckOutRequest;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.entity.BookIssue;
import com.aman.LibraryManagementSystem.entity.Fine;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.enums.FineStatus;
import com.aman.LibraryManagementSystem.enums.IssueStatus;
import com.aman.LibraryManagementSystem.enums.MemberStatus;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.enums.Role;
import com.aman.LibraryManagementSystem.exception.issue.BookAlreadyIssuedException;
import com.aman.LibraryManagementSystem.repository.BookCopyRepository;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import com.aman.LibraryManagementSystem.repository.FineRepository;
import com.aman.LibraryManagementSystem.repository.MemberRepository;
import com.aman.LibraryManagementSystem.service.BookIssueService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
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
class BarcodeCirculationIntegrationTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private BookRepository bookRepository;

    @Autowired private BookCopyRepository bookCopyRepository;

    @Autowired private BookIssueRepository bookIssueRepository;

    @Autowired private MemberRepository memberRepository;

    @Autowired private FineRepository fineRepository;

    @Autowired private BookIssueService bookIssueService;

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
    void shouldLookupCheckOutByEmailAndCheckInOnTimeByBarcode() throws Exception {
        Book book =
                bookRepository.save(
                        new Book(
                                "Clean Code",
                                "Robert C. Martin",
                                "9780132350884",
                                BookCategory.PROGRAMMING));
        BookCopy copy =
                bookCopyRepository.save(
                        new BookCopy(book, "9780132350884-001", BookStatus.AVAILABLE));
        Member member =
                memberRepository.save(
                        new Member(
                                "Alice Reader",
                                "alice@library.test",
                                "9000000001",
                                MembershipType.STUDENT));

        // 1. Direct copy lookup by barcode
        mockMvc.perform(
                        get("/books/copies/barcode/{barcode}", copy.getBarcode())
                                .with(librarianJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(copy.getId()))
                .andExpect(jsonPath("$.bookId").value(book.getId()))
                .andExpect(jsonPath("$.barcode").value("9780132350884-001"))
                .andExpect(jsonPath("$.status").value("AVAILABLE"));

        // 2. Single-scan checkout by email (case-insensitive with surrounding whitespace)
        mockMvc.perform(
                        post("/book-issues/check-out-by-barcode")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "itemBarcode": "  9780132350884-001  ",
                                          "memberEmail": "  ALICE@LIBRARY.TEST  "
                                        }
                                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookId").value(book.getId()))
                .andExpect(jsonPath("$.copyId").value(copy.getId()))
                .andExpect(jsonPath("$.copyBarcode").value("9780132350884-001"))
                .andExpect(jsonPath("$.memberId").value(member.getId()))
                .andExpect(jsonPath("$.issueStatus").value("ISSUED"));

        assertThat(bookCopyRepository.findByBarcode("9780132350884-001").orElseThrow().getStatus())
                .isEqualTo(BookStatus.ISSUED);
        assertThat(bookRepository.findById(book.getId()).orElseThrow().getStatus())
                .isEqualTo(BookStatus.ISSUED);

        // 3. Duplicate scan of already issued copy returns 409
        mockMvc.perform(
                        post("/issues/check-out-by-barcode")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "itemBarcode": "9780132350884-001",
                                          "memberId": %d
                                        }
                                        """
                                                .formatted(member.getId())))
                .andExpect(status().isConflict());

        // 4. Single-scan checkin by barcode
        mockMvc.perform(
                        post("/book-issues/check-in-by-barcode")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "itemBarcode": "  9780132350884-001  "
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.issueStatus").value("RETURNED"))
                .andExpect(jsonPath("$.copyBarcode").value("9780132350884-001"))
                .andExpect(jsonPath("$.overdueDays").value(0));

        assertThat(bookCopyRepository.findByBarcode("9780132350884-001").orElseThrow().getStatus())
                .isEqualTo(BookStatus.AVAILABLE);
        assertThat(bookRepository.findById(book.getId()).orElseThrow().getStatus())
                .isEqualTo(BookStatus.AVAILABLE);

        // 5. Re-scanning returned copy with no active loan returns 404
        mockMvc.perform(
                        post("/issues/check-in-by-barcode")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "itemBarcode": "9780132350884-001"
                                        }
                                        """))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldCheckInOverdueLoanByBarcodeAndCreateUnpaidFine() throws Exception {
        Book book =
                bookRepository.save(
                        new Book(
                                "Effective Java",
                                "Joshua Bloch",
                                "9780134685991",
                                BookCategory.PROGRAMMING));
        book.setStatus(BookStatus.ISSUED);
        bookRepository.save(book);

        BookCopy copy =
                bookCopyRepository.save(new BookCopy(book, "9780134685991-001", BookStatus.ISSUED));
        Member member =
                memberRepository.save(
                        new Member(
                                "Bob Overdue",
                                "bob@library.test",
                                "9000000002",
                                MembershipType.STUDENT));

        BookIssue overdueIssue =
                bookIssueRepository.save(
                        new BookIssue(
                                book,
                                copy,
                                member,
                                LocalDate.now().minusDays(20),
                                LocalDate.now().minusDays(5),
                                null,
                                IssueStatus.OVERDUE));

        mockMvc.perform(
                        post("/book-issues/check-in-by-barcode")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "itemBarcode": "9780134685991-001"
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(overdueIssue.getId()))
                .andExpect(jsonPath("$.issueStatus").value("RETURNED"))
                .andExpect(jsonPath("$.overdueDays").value(5))
                .andExpect(jsonPath("$.fineStatus").value("UNPAID"));

        assertThat(bookCopyRepository.findById(copy.getId()).orElseThrow().getStatus())
                .isEqualTo(BookStatus.AVAILABLE);
        assertThat(bookRepository.findById(book.getId()).orElseThrow().getStatus())
                .isEqualTo(BookStatus.AVAILABLE);

        List<Fine> fines = fineRepository.findAll();
        assertThat(fines).hasSize(1);
        assertThat(fines.getFirst().getStatus()).isEqualTo(FineStatus.UNPAID);
        assertThat(fines.getFirst().getAmount()).isGreaterThan(BigDecimal.ZERO);
    }

    @Test
    void shouldValidateMemberErrorsAndConflictingIdentifiersOnBarcodeCheckout() throws Exception {
        Book book =
                bookRepository.save(
                        new Book(
                                "Domain-Driven Design",
                                "Eric Evans",
                                "9780321125217",
                                BookCategory.PROGRAMMING));
        bookCopyRepository.save(new BookCopy(book, "9780321125217-001", BookStatus.AVAILABLE));

        Member alice =
                memberRepository.save(
                        new Member(
                                "Alice", "alice@library.test", "9000000003", MembershipType.STAFF));
        Member suspended =
                memberRepository.save(
                        new Member(
                                "Suspended User",
                                "suspended@library.test",
                                "9000000004",
                                MembershipType.STUDENT));
        suspended.setStatus(MemberStatus.SUSPENDED);
        memberRepository.save(suspended);

        // Conflicting memberId and memberEmail -> 400
        mockMvc.perform(
                        post("/book-issues/check-out-by-barcode")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "itemBarcode": "9780321125217-001",
                                          "memberId": %d,
                                          "memberEmail": "suspended@library.test"
                                        }
                                        """
                                                .formatted(alice.getId())))
                .andExpect(status().isBadRequest());

        // Unknown barcode -> 404
        mockMvc.perform(
                        post("/book-issues/check-out-by-barcode")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "itemBarcode": "NON-EXISTENT-BC",
                                          "memberId": %d
                                        }
                                        """
                                                .formatted(alice.getId())))
                .andExpect(status().isNotFound());

        // Unknown member email -> 404
        mockMvc.perform(
                        post("/book-issues/check-out-by-barcode")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "itemBarcode": "9780321125217-001",
                                          "memberEmail": "nobody@library.test"
                                        }
                                        """))
                .andExpect(status().isNotFound());

        // Suspended member -> 409
        mockMvc.perform(
                        post("/book-issues/check-out-by-barcode")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "itemBarcode": "9780321125217-001",
                                          "memberEmail": "suspended@library.test"
                                        }
                                        """))
                .andExpect(status().isConflict());
    }

    @Test
    void shouldPreventDoubleIssueUnderConcurrentBarcodeCheckouts() throws Exception {
        Book book =
                bookRepository.save(
                        new Book(
                                "Java Concurrency in Practice",
                                "Brian Goetz",
                                "9780321349606",
                                BookCategory.PROGRAMMING));
        bookCopyRepository.save(new BookCopy(book, "9780321349606-001", BookStatus.AVAILABLE));

        Member m1 =
                memberRepository.save(
                        new Member(
                                "Patron One",
                                "one@library.test",
                                "9000000010",
                                MembershipType.STUDENT));
        Member m2 =
                memberRepository.save(
                        new Member(
                                "Patron Two",
                                "two@library.test",
                                "9000000011",
                                MembershipType.STUDENT));

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> f1 =
                    pool.submit(
                            () -> {
                                ready.countDown();
                                try {
                                    start.await(5, TimeUnit.SECONDS);
                                    bookIssueService.checkOutByBarcode(
                                            new BarcodeCheckOutRequest(
                                                    "9780321349606-001", m1.getId(), null));
                                    successes.incrementAndGet();
                                } catch (BookAlreadyIssuedException ex) {
                                    conflicts.incrementAndGet();
                                } catch (InterruptedException ex) {
                                    Thread.currentThread().interrupt();
                                }
                            });
            Future<?> f2 =
                    pool.submit(
                            () -> {
                                ready.countDown();
                                try {
                                    start.await(5, TimeUnit.SECONDS);
                                    bookIssueService.checkOutByBarcode(
                                            new BarcodeCheckOutRequest(
                                                    "9780321349606-001", m2.getId(), null));
                                    successes.incrementAndGet();
                                } catch (BookAlreadyIssuedException ex) {
                                    conflicts.incrementAndGet();
                                } catch (InterruptedException ex) {
                                    Thread.currentThread().interrupt();
                                }
                            });

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            f1.get(15, TimeUnit.SECONDS);
            f2.get(15, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertThat(successes.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(1);
        assertThat(bookIssueRepository.count()).isEqualTo(1);
    }
}
