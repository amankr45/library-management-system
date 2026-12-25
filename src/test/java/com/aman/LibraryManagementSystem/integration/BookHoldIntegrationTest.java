package com.aman.LibraryManagementSystem.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.entity.BookHold;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.enums.HoldStatus;
import com.aman.LibraryManagementSystem.enums.MemberStatus;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.enums.Role;
import com.aman.LibraryManagementSystem.repository.BookCopyRepository;
import com.aman.LibraryManagementSystem.repository.BookHoldRepository;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import com.aman.LibraryManagementSystem.repository.MemberRepository;
import com.aman.LibraryManagementSystem.service.HoldExpirationScheduler;
import java.time.Clock;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class BookHoldIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private BookRepository bookRepository;
    @Autowired private BookCopyRepository bookCopyRepository;
    @Autowired private BookIssueRepository bookIssueRepository;
    @Autowired private BookHoldRepository bookHoldRepository;
    @Autowired private MemberRepository memberRepository;
    @Autowired private HoldExpirationScheduler holdExpirationScheduler;
    @Autowired private Clock clock;

    private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor librarianJwt() {
        return jwt().jwt(builder -> builder.claim("role", Role.LIBRARIAN.name()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + Role.LIBRARIAN.name()));
    }

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        bookHoldRepository.deleteAll();
        bookIssueRepository.deleteAll();
        bookCopyRepository.deleteAll();
        bookRepository.deleteAll();
        memberRepository.deleteAll();
    }

    @Test
    void shouldRunEndToEndFifoHoldsLifecycleTrappingRenewalBlockCancelAndFulfill()
            throws Exception {
        Book book =
                bookRepository.save(
                        new Book(
                                "Clean Architecture",
                                "Robert C. Martin",
                                "9780134494166",
                                BookCategory.PROGRAMMING));
        BookCopy copy = bookCopyRepository.save(new BookCopy(book, "CA-001", BookStatus.AVAILABLE));

        Member borrowerA =
                createMember("Borrower A", "borrower.a@example.com", MembershipType.STUDENT);
        Member patronB = createMember("Patron B", "patron.b@example.com", MembershipType.STUDENT);
        Member patronC = createMember("Patron C", "patron.c@example.com", MembershipType.FACULTY);

        // Reject hold when an available copy exists
        mockMvc.perform(
                        post("/holds")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {"bookId": %d, "memberId": %d}
                                        """
                                                .formatted(book.getId(), patronB.getId())))
                .andExpect(status().isConflict());

        // Issue only copy to Borrower A
        MvcResult issueResult =
                mockMvc.perform(
                                post("/book-issues")
                                        .with(librarianJwt())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"bookId": %d, "memberId": %d}
                                                """
                                                        .formatted(
                                                                book.getId(), borrowerA.getId())))
                        .andExpect(status().isCreated())
                        .andReturn();
        Long issueAId =
                objectMapper
                        .readTree(issueResult.getResponse().getContentAsString())
                        .get("id")
                        .asLong();

        // Reject hold by Borrower A who already has an active loan
        mockMvc.perform(
                        post("/holds")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {"bookId": %d, "memberId": %d}
                                        """
                                                .formatted(book.getId(), borrowerA.getId())))
                .andExpect(status().isConflict());

        // Patron B joins queue -> position 1
        MvcResult holdBResult =
                mockMvc.perform(
                                post("/holds")
                                        .with(librarianJwt())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"bookId": %d, "memberId": %d}
                                                """
                                                        .formatted(book.getId(), patronB.getId())))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("QUEUED"))
                        .andExpect(jsonPath("$.queuePosition").value(1))
                        .andReturn();
        Long holdBId =
                objectMapper
                        .readTree(holdBResult.getResponse().getContentAsString())
                        .get("id")
                        .asLong();

        // Duplicate hold by Patron B is rejected
        mockMvc.perform(
                        post("/holds")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {"bookId": %d, "memberId": %d}
                                        """
                                                .formatted(book.getId(), patronB.getId())))
                .andExpect(status().isConflict());

        // Patron C joins queue -> position 2
        MvcResult holdCResult =
                mockMvc.perform(
                                post("/holds")
                                        .with(librarianJwt())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"bookId": %d, "memberId": %d}
                                                """
                                                        .formatted(book.getId(), patronC.getId())))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("QUEUED"))
                        .andExpect(jsonPath("$.queuePosition").value(2))
                        .andReturn();
        Long holdCId =
                objectMapper
                        .readTree(holdCResult.getResponse().getContentAsString())
                        .get("id")
                        .asLong();

        // Borrower A cannot renew while another patron waits
        mockMvc.perform(put("/book-issues/{id}/renew", issueAId).with(librarianJwt()))
                .andExpect(status().isConflict());

        // Return Borrower A's copy -> traps Patron B's hold, copy & book become RESERVED
        mockMvc.perform(put("/book-issues/{id}/return", issueAId).with(librarianJwt()))
                .andExpect(status().isOk());

        BookCopy updatedCopy = bookCopyRepository.findById(copy.getId()).orElseThrow();
        Book updatedBook = bookRepository.findById(book.getId()).orElseThrow();
        assertThat(updatedCopy.getStatus()).isEqualTo(BookStatus.RESERVED);
        assertThat(updatedBook.getStatus()).isEqualTo(BookStatus.RESERVED);

        mockMvc.perform(get("/holds/{id}", holdBId).with(librarianJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY_FOR_PICKUP"))
                .andExpect(jsonPath("$.bookCopyId").value(copy.getId()))
                .andExpect(jsonPath("$.pickupExpiresAt").isNotEmpty());

        mockMvc.perform(get("/holds/{id}", holdCId).with(librarianJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.queuePosition").value(1));

        // Manual PATCH/PUT copy status rejects direct RESERVED and rejects overwriting reserved
        // copy
        mockMvc.perform(
                        patch("/books/{id}/copies/{copyId}", book.getId(), copy.getId())
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\": \"RESERVED\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(
                        put("/books/{id}/copies/{copyId}", book.getId(), copy.getId())
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\": \"AVAILABLE\"}"))
                .andExpect(status().isBadRequest());

        // Patron C cannot check out Patron B's reserved copy
        mockMvc.perform(
                        post("/book-issues")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {"bookId": %d, "memberId": %d, "copyId": %d}
                                        """
                                                .formatted(
                                                        book.getId(),
                                                        patronC.getId(),
                                                        copy.getId())))
                .andExpect(status().isConflict());

        // Cancel Patron B's READY_FOR_PICKUP hold -> promotes Patron C
        mockMvc.perform(put("/holds/{id}/cancel", holdBId).with(librarianJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(get("/holds/{id}", holdCId).with(librarianJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY_FOR_PICKUP"))
                .andExpect(jsonPath("$.bookCopyId").value(copy.getId()));

        // Patron C checks out the reserved copy -> hold becomes FULFILLED
        mockMvc.perform(
                        post("/book-issues")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {"bookId": %d, "memberId": %d}
                                        """
                                                .formatted(book.getId(), patronC.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.copyId").value(copy.getId()));

        mockMvc.perform(get("/holds/{id}", holdCId).with(librarianJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FULFILLED"))
                .andExpect(jsonPath("$.fulfilledAt").isNotEmpty());
    }

    @Test
    void shouldExpireOverdueReadyHoldAndReleaseCopyToAvailable() throws Exception {
        Book book =
                bookRepository.save(
                        new Book(
                                "Refactoring",
                                "Martin Fowler",
                                "9780134757599",
                                BookCategory.PROGRAMMING));
        BookCopy copy =
                bookCopyRepository.save(new BookCopy(book, "REF-001", BookStatus.AVAILABLE));

        Member borrower = createMember("Borrower", "borrower@example.com", MembershipType.STUDENT);
        Member waiter = createMember("Waiter", "waiter@example.com", MembershipType.STUDENT);

        MvcResult issueResult =
                mockMvc.perform(
                                post("/book-issues")
                                        .with(librarianJwt())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"bookId": %d, "memberId": %d}
                                                """
                                                        .formatted(book.getId(), borrower.getId())))
                        .andExpect(status().isCreated())
                        .andReturn();
        Long issueId =
                objectMapper
                        .readTree(issueResult.getResponse().getContentAsString())
                        .get("id")
                        .asLong();

        MvcResult holdResult =
                mockMvc.perform(
                                post("/holds")
                                        .with(librarianJwt())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"bookId": %d, "memberId": %d}
                                                """
                                                        .formatted(book.getId(), waiter.getId())))
                        .andExpect(status().isCreated())
                        .andReturn();
        Long holdId =
                objectMapper
                        .readTree(holdResult.getResponse().getContentAsString())
                        .get("id")
                        .asLong();

        // Return book -> waiter hold becomes READY_FOR_PICKUP
        mockMvc.perform(put("/book-issues/{id}/return", issueId).with(librarianJwt()))
                .andExpect(status().isOk());

        // Move pickupExpiresAt into the past and run scheduler
        BookHold readyHold = bookHoldRepository.findById(holdId).orElseThrow();
        readyHold.setPickupExpiresAt(clock.instant().minus(Duration.ofHours(2)));
        bookHoldRepository.save(readyHold);

        int expiredCount = holdExpirationScheduler.expireOverdueHolds();
        assertThat(expiredCount).isEqualTo(1);

        BookHold expiredHold = bookHoldRepository.findById(holdId).orElseThrow();
        assertThat(expiredHold.getStatus()).isEqualTo(HoldStatus.EXPIRED);

        BookCopy releasedCopy = bookCopyRepository.findById(copy.getId()).orElseThrow();
        Book releasedBook = bookRepository.findById(book.getId()).orElseThrow();
        assertThat(releasedCopy.getStatus()).isEqualTo(BookStatus.AVAILABLE);
        assertThat(releasedBook.getStatus()).isEqualTo(BookStatus.AVAILABLE);
    }

    @Test
    void shouldEnforceMaxActiveHoldsFromCirculationPolicy() throws Exception {
        // Set STUDENT maxActiveHolds to 1 via /circulation-policies
        mockMvc.perform(
                        put("/circulation-policies/STUDENT")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                            "loanDurationDays": 14,
                                            "maxActiveLoans": 3,
                                            "maxRenewals": 2,
                                            "renewalDurationDays": 7,
                                            "maxActiveHolds": 1,
                                            "holdPickupWindowDays": 3
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxActiveHolds").value(1));

        Book book1 =
                bookRepository.save(
                        new Book(
                                "Book One",
                                "Author One",
                                "9780132350884",
                                BookCategory.PROGRAMMING));
        bookCopyRepository.save(new BookCopy(book1, "B1-001", BookStatus.ISSUED));
        Book book2 =
                bookRepository.save(
                        new Book(
                                "Book Two",
                                "Author Two",
                                "9780201633610",
                                BookCategory.PROGRAMMING));
        bookCopyRepository.save(new BookCopy(book2, "B2-001", BookStatus.ISSUED));

        Member student =
                createMember("Student", "student.limit@example.com", MembershipType.STUDENT);

        mockMvc.perform(
                        post("/holds")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {"bookId": %d, "memberId": %d}
                                        """
                                                .formatted(book1.getId(), student.getId())))
                .andExpect(status().isCreated());

        MvcResult limitError =
                mockMvc.perform(
                                post("/holds")
                                        .with(librarianJwt())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"bookId": %d, "memberId": %d}
                                                """
                                                        .formatted(book2.getId(), student.getId())))
                        .andExpect(status().isConflict())
                        .andReturn();
        JsonNode body = objectMapper.readTree(limitError.getResponse().getContentAsString());
        assertThat(body.get("message").asText()).contains("maximum active hold limit of 1");
    }

    private Member createMember(String name, String email, MembershipType type) {
        Member member = new Member(name, email, "5551234567", type);
        member.setStatus(MemberStatus.ACTIVE);
        return memberRepository.save(member);
    }
}
