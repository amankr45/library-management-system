package com.aman.LibraryManagementSystem.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aman.LibraryManagementSystem.config.BookCopyMigrationRunner;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.entity.BookIssue;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.enums.IssueStatus;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.enums.Role;
import com.aman.LibraryManagementSystem.repository.BookCopyRepository;
import com.aman.LibraryManagementSystem.repository.BookCopyStatusCount;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import com.aman.LibraryManagementSystem.repository.MemberRepository;
import jakarta.persistence.EntityManagerFactory;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class BookCopyAndBatchIntegrationTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private BookRepository bookRepository;

    @Autowired private BookCopyRepository bookCopyRepository;

    @Autowired private BookIssueRepository bookIssueRepository;

    @Autowired private MemberRepository memberRepository;

    @Autowired private BookCopyMigrationRunner migrationRunner;

    @Autowired private EntityManagerFactory entityManagerFactory;

    private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor librarianJwt() {
        return jwt().jwt(builder -> builder.claim("role", Role.LIBRARIAN.name()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + Role.LIBRARIAN.name()));
    }

    @BeforeEach
    void cleanDatabase() {
        bookIssueRepository.deleteAll();
        bookCopyRepository.deleteAll();
        bookRepository.deleteAll();
        memberRepository.deleteAll();
    }

    @Test
    void shouldImport100RowCatalogCsvInOneApiCall() throws Exception {
        StringBuilder csv = new StringBuilder("title,author,isbn,category,copies\n");
        for (int i = 0; i < 100; i++) {
            String isbn13 = generateValidIsbn13(978010000000L + i);
            csv.append("Book Title ")
                    .append(i + 1)
                    .append(",Author Name")
                    .append(',')
                    .append(isbn13)
                    .append(",PROGRAMMING,2\n");
        }

        MockMultipartFile file =
                new MockMultipartFile(
                        "file",
                        "libib-100.csv",
                        "text/csv",
                        csv.toString().getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/books/import").file(file).with(librarianJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRows").value(100))
                .andExpect(jsonPath("$.succeededRows").value(100))
                .andExpect(jsonPath("$.failedRows").value(0))
                .andExpect(jsonPath("$.titlesCreated").value(100))
                .andExpect(jsonPath("$.existingTitlesMatched").value(0))
                .andExpect(jsonPath("$.copiesCreated").value(200))
                .andExpect(jsonPath("$.errors").isEmpty());

        assertThat(bookRepository.count()).isEqualTo(100);
        assertThat(bookCopyRepository.count()).isEqualTo(200);
    }

    @Test
    void shouldHandlePartialFailureCsvImportWithIsbn10XUnicodeAuthorsAndUpsert() throws Exception {
        String csvContent =
                """
                title,author,isbn,category,copies
                One Hundred Years of Solitude,Gabriel García Márquez,0-8044-2957-x,FICTION,2
                Design Patterns,"Erich Gamma, Richard Helm",978-0-201-63361-0,PROGRAMMING,1
                Bad ISBN Row,Valid Author,0-8044-2957-9,FICTION,1
                One Hundred Years of Solitude,Gabriel García Márquez,0 8044 2957 X,FICTION,3
                Invalid Category Row,Valid Author,9780132350884,UNKNOWN_CAT,1
                """;

        MockMultipartFile file =
                new MockMultipartFile(
                        "file",
                        "partial.csv",
                        "text/csv",
                        csvContent.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/books/import").file(file).with(librarianJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRows").value(5))
                .andExpect(jsonPath("$.succeededRows").value(3))
                .andExpect(jsonPath("$.failedRows").value(2))
                .andExpect(jsonPath("$.titlesCreated").value(2))
                .andExpect(jsonPath("$.existingTitlesMatched").value(1))
                .andExpect(jsonPath("$.copiesCreated").value(6))
                .andExpect(jsonPath("$.errors.length()").value(2))
                .andExpect(jsonPath("$.errors[0].lineNumber").value(4))
                .andExpect(jsonPath("$.errors[1].lineNumber").value(6));

        Book garcia = bookRepository.findByIsbn("080442957X").orElseThrow();
        assertThat(garcia.getAuthor()).isEqualTo("Gabriel García Márquez");
        assertThat(bookCopyRepository.countByBookId(garcia.getId())).isEqualTo(5);

        Book gof = bookRepository.findByIsbn("9780201633610").orElseThrow();
        assertThat(gof.getAuthor()).isEqualTo("Erich Gamma, Richard Helm");
        assertThat(bookCopyRepository.countByBookId(gof.getId())).isEqualTo(1);
    }

    @Test
    void shouldSupportJsonBatchImportUpsertAndPartialErrors() throws Exception {
        String jsonBody =
                """
                [
                  {
                    "title": "Clean Code",
                    "author": "Robert C. Martin",
                    "isbn": "978-0-13-235088-4",
                    "category": "PROGRAMMING",
                    "copies": 2
                  },
                  {
                    "title": "Clean Code",
                    "author": "Robert C. Martin",
                    "isbn": "9780132350884",
                    "category": "PROGRAMMING",
                    "copies": 3
                  },
                  {
                    "title": "Invalid Author Book",
                    "author": "Bad@Author#123",
                    "isbn": "0-8044-2957-X",
                    "category": "FICTION",
                    "copies": 1
                  }
                ]
                """;

        mockMvc.perform(
                        post("/books/batch")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(jsonBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRows").value(3))
                .andExpect(jsonPath("$.succeededRows").value(2))
                .andExpect(jsonPath("$.failedRows").value(1))
                .andExpect(jsonPath("$.titlesCreated").value(1))
                .andExpect(jsonPath("$.existingTitlesMatched").value(1))
                .andExpect(jsonPath("$.copiesCreated").value(5))
                .andExpect(jsonPath("$.errors[0].lineNumber").value(3));

        Book cleanCode = bookRepository.findByIsbn("9780132350884").orElseThrow();
        mockMvc.perform(get("/books/{id}", cleanCode.getId()).with(librarianJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCopies").value(5))
                .andExpect(jsonPath("$.availableCopies").value(5))
                .andExpect(jsonPath("$.status").value("AVAILABLE"));
    }

    @Test
    void shouldAllowThreeConcurrentLoansAndRejectFourthUntilOneIsReturned() throws Exception {
        // Create book with 1 initial copy, then add 2 more via /books/{id}/copies
        mockMvc.perform(
                        post("/books")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "title": "Effective Java",
                                          "author": "Joshua Bloch",
                                          "isbn": "9780134685991",
                                          "category": "PROGRAMMING"
                                        }
                                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalCopies").value(1))
                .andExpect(jsonPath("$.availableCopies").value(1));

        Book book = bookRepository.findByIsbn("9780134685991").orElseThrow();

        mockMvc.perform(
                        post("/books/{id}/copies", book.getId())
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        { "count": 2 }
                                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(2));

        Member m1 =
                memberRepository.save(
                        new Member(
                                "Alice", "alice@test.com", "9000000001", MembershipType.STUDENT));
        Member m2 =
                memberRepository.save(
                        new Member("Bob", "bob@test.com", "9000000002", MembershipType.STUDENT));
        Member m3 =
                memberRepository.save(
                        new Member(
                                "Carol", "carol@test.com", "9000000003", MembershipType.FACULTY));
        Member m4 =
                memberRepository.save(
                        new Member("Dave", "dave@test.com", "9000000004", MembershipType.STAFF));

        // Issue 3 copies to 3 members
        MvcResult firstIssueResult =
                mockMvc.perform(
                                post("/issues")
                                        .with(librarianJwt())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"bookId\":"
                                                        + book.getId()
                                                        + ",\"memberId\":"
                                                        + m1.getId()
                                                        + "}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.copyId").isNumber())
                        .andReturn();

        mockMvc.perform(
                        post("/book-issues")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"bookId\":"
                                                + book.getId()
                                                + ",\"memberId\":"
                                                + m2.getId()
                                                + "}"))
                .andExpect(status().isCreated());

        mockMvc.perform(
                        post("/issues")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"bookId\":"
                                                + book.getId()
                                                + ",\"memberId\":"
                                                + m3.getId()
                                                + "}"))
                .andExpect(status().isCreated());

        // 4th checkout must fail with 409 Conflict
        mockMvc.perform(
                        post("/issues")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"bookId\":"
                                                + book.getId()
                                                + ",\"memberId\":"
                                                + m4.getId()
                                                + "}"))
                .andExpect(status().isConflict());

        // Title shows 3 total, 0 available, status ISSUED
        mockMvc.perform(get("/books/{id}", book.getId()).with(librarianJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCopies").value(3))
                .andExpect(jsonPath("$.availableCopies").value(0))
                .andExpect(jsonPath("$.status").value("ISSUED"));

        // Return first issue via POST /issues/{id}/return
        List<BookIssue> issues = bookIssueRepository.findByMemberIdOrderByIssueDateDesc(m1.getId());
        Long firstIssueId = issues.getFirst().getId();
        assertThat(firstIssueResult.getResponse().getContentAsString())
                .contains("\"id\":" + firstIssueId);

        mockMvc.perform(post("/issues/{id}/return", firstIssueId).with(librarianJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.issueStatus").value("RETURNED"));

        // Now 4th member can check out the returned copy
        mockMvc.perform(
                        post("/issues")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"bookId\":"
                                                + book.getId()
                                                + ",\"memberId\":"
                                                + m4.getId()
                                                + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.copyId").value(issues.getFirst().getBookCopy().getId()));
    }

    @Test
    void shouldAllowCheckoutWhenAnotherCopyIsDamagedOrLostAndRestoreOnlyReturnedCopy()
            throws Exception {
        mockMvc.perform(
                        post("/books")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "title": "Clean Architecture",
                                          "author": "Robert C. Martin",
                                          "isbn": "9780134494166",
                                          "category": "PROGRAMMING",
                                          "copies": 3
                                        }
                                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalCopies").value(3))
                .andExpect(jsonPath("$.availableCopies").value(3));

        Book book = bookRepository.findByIsbn("9780134494166").orElseThrow();
        List<BookCopy> copies = bookCopyRepository.findByBookIdOrderByIdAsc(book.getId());
        assertThat(copies).hasSize(3);

        // Mark copy 0 as DAMAGED, copy 1 as LOST
        mockMvc.perform(
                        patch("/books/{id}/copies/{copyId}", book.getId(), copies.get(0).getId())
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"DAMAGED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DAMAGED"));

        mockMvc.perform(
                        patch("/books/{id}/copies/{copyId}", book.getId(), copies.get(1).getId())
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"LOST\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LOST"));

        // Book should still be AVAILABLE with 1 available copy
        mockMvc.perform(get("/books/{id}", book.getId()).with(librarianJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCopies").value(3))
                .andExpect(jsonPath("$.availableCopies").value(1))
                .andExpect(jsonPath("$.status").value("AVAILABLE"));

        // Issue the remaining available copy (copy 2)
        Member member =
                memberRepository.save(
                        new Member("Eve", "eve@test.com", "9000000005", MembershipType.STUDENT));
        mockMvc.perform(
                        post("/book-issues")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"bookId\":"
                                                + book.getId()
                                                + ",\"memberId\":"
                                                + member.getId()
                                                + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.copyId").value(copies.get(2).getId()));

        // Return that copy -> copy 2 becomes AVAILABLE, copies 0 and 1 stay DAMAGED and LOST
        Long issueId =
                bookIssueRepository
                        .findByMemberIdOrderByIssueDateDesc(member.getId())
                        .getFirst()
                        .getId();
        mockMvc.perform(put("/book-issues/{id}/return", issueId).with(librarianJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.issueStatus").value("RETURNED"));

        List<BookCopy> refreshedCopies = bookCopyRepository.findByBookIdOrderByIdAsc(book.getId());
        assertThat(refreshedCopies.get(0).getStatus()).isEqualTo(BookStatus.DAMAGED);
        assertThat(refreshedCopies.get(1).getStatus()).isEqualTo(BookStatus.LOST);
        assertThat(refreshedCopies.get(2).getStatus()).isEqualTo(BookStatus.AVAILABLE);
    }

    @Test
    void shouldBackfillLegacyBooksAndIssuesIdempotently() {
        Book legacyBook =
                bookRepository.save(
                        new Book(
                                "Legacy Book",
                                "Legacy Author",
                                "080442957X",
                                BookCategory.HISTORY));
        legacyBook.setStatus(BookStatus.ISSUED);
        bookRepository.save(legacyBook);

        Member member =
                memberRepository.save(
                        new Member(
                                "Frank", "frank@test.com", "9000000006", MembershipType.STUDENT));

        BookIssue legacyIssue =
                bookIssueRepository.save(
                        new BookIssue(
                                legacyBook,
                                member,
                                LocalDate.now().minusDays(2),
                                LocalDate.now().plusDays(12),
                                null,
                                IssueStatus.ISSUED));

        assertThat(bookCopyRepository.countByBookId(legacyBook.getId())).isZero();
        assertThat(legacyIssue.getBookCopy()).isNull();

        // First backfill run
        migrationRunner.backfillMissingCopiesAndIssues();

        List<BookCopy> copiesAfterFirstRun =
                bookCopyRepository.findByBookIdOrderByIdAsc(legacyBook.getId());
        assertThat(copiesAfterFirstRun).hasSize(1);
        assertThat(copiesAfterFirstRun.getFirst().getStatus()).isEqualTo(BookStatus.ISSUED);

        BookIssue linkedIssue = bookIssueRepository.findById(legacyIssue.getId()).orElseThrow();
        assertThat(linkedIssue.getBookCopy()).isNotNull();
        assertThat(linkedIssue.getBookCopy().getId())
                .isEqualTo(copiesAfterFirstRun.getFirst().getId());

        // Second backfill run should be a no-op
        migrationRunner.backfillMissingCopiesAndIssues();
        assertThat(bookCopyRepository.countByBookId(legacyBook.getId())).isEqualTo(1);
    }

    @Test
    void shouldEnforceBatchRowLimitGuardrail() throws Exception {
        StringBuilder csv = new StringBuilder("title,author,isbn,category\n");
        for (int i = 0; i < 1001; i++) {
            csv.append("Title ").append(i).append(",Author Name,9780132350884,PROGRAMMING\n");
        }

        MockMultipartFile oversizedRowsFile =
                new MockMultipartFile(
                        "file",
                        "too-many-rows.csv",
                        "text/csv",
                        csv.toString().getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/books/import").file(oversizedRowsFile).with(librarianJwt()))
                .andExpect(status().isBadRequest())
                .andExpect(
                        jsonPath("$.message")
                                .value("CSV import exceeds maximum allowed row limit of 1000"));
    }

    @Test
    void shouldReturnAccurateCountsAndDerivedStatusAcrossCatalogUpdateAndBatchUpsert()
            throws Exception {
        mockMvc.perform(
                        post("/books")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "title": "Domain Driven Design",
                                          "author": "Eric Evans",
                                          "isbn": "9780321125217",
                                          "category": "PROGRAMMING",
                                          "copies": 2
                                        }
                                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalCopies").value(2))
                .andExpect(jsonPath("$.availableCopies").value(2))
                .andExpect(jsonPath("$.status").value("AVAILABLE"));

        Book book = bookRepository.findByIsbn("9780321125217").orElseThrow();
        List<BookCopy> copies = bookCopyRepository.findByBookIdOrderByIdAsc(book.getId());

        // Mark both copies as DAMAGED and LOST -> book derived status becomes DAMAGED
        mockMvc.perform(
                        patch("/books/{id}/copies/{copyId}", book.getId(), copies.get(0).getId())
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"DAMAGED\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(
                        patch("/books/{id}/copies/{copyId}", book.getId(), copies.get(1).getId())
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"status\":\"LOST\"}"))
                .andExpect(status().isOk());

        // PUT /books/{id} returns updated metadata plus exact counts and derived DAMAGED status
        mockMvc.perform(
                        put("/books/{id}", book.getId())
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "title": "Domain-Driven Design",
                                          "author": "Eric Evans",
                                          "isbn": "9780321125217",
                                          "category": "PROGRAMMING"
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Domain-Driven Design"))
                .andExpect(jsonPath("$.totalCopies").value(2))
                .andExpect(jsonPath("$.availableCopies").value(0))
                .andExpect(jsonPath("$.status").value("DAMAGED"));

        // GET /books catalog reflects the exact same counts and status
        mockMvc.perform(get("/books").with(librarianJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].totalCopies").value(2))
                .andExpect(jsonPath("$.content[0].availableCopies").value(0))
                .andExpect(jsonPath("$.content[0].status").value("DAMAGED"));

        // Batch import matching existing ISBN adds 1 AVAILABLE copy -> derived status flips to
        // AVAILABLE
        mockMvc.perform(
                        post("/books/batch")
                                .with(librarianJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        [
                                          {
                                            "title": "Domain-Driven Design",
                                            "author": "Eric Evans",
                                            "isbn": "9780321125217",
                                            "category": "PROGRAMMING",
                                            "copies": 1
                                          }
                                        ]
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.existingTitlesMatched").value(1))
                .andExpect(jsonPath("$.copiesCreated").value(1));

        mockMvc.perform(get("/books/{id}", book.getId()).with(librarianJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCopies").value(3))
                .andExpect(jsonPath("$.availableCopies").value(1))
                .andExpect(jsonPath("$.status").value("AVAILABLE"));

        assertThat(bookRepository.findById(book.getId()).orElseThrow().getStatus())
                .isEqualTo(BookStatus.AVAILABLE);
    }

    @Test
    void shouldAvoidHydratingBookCopyEntitiesDuringCatalogReadAndCapGroupedRows() throws Exception {
        Book book =
                bookRepository.save(
                        new Book(
                                "Refactoring",
                                "Martin Fowler",
                                "9780134757599",
                                BookCategory.PROGRAMMING));
        BookStatus[] allStatuses = BookStatus.values();
        for (int i = 0; i < 30; i++) {
            bookCopyRepository.save(
                    new BookCopy(book, "REF-" + i, allStatuses[i % allStatuses.length]));
        }
        bookCopyRepository.flush();

        List<BookCopyStatusCount> groupedRows =
                bookCopyRepository.countStatusByBookId(book.getId());
        assertThat(groupedRows).hasSizeLessThanOrEqualTo(5);

        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        mockMvc.perform(get("/books?size=20").with(librarianJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].totalCopies").value(30))
                .andExpect(jsonPath("$.content[0].availableCopies").value(6))
                .andExpect(jsonPath("$.content[0].status").value("AVAILABLE"));

        assertThat(statistics.getEntityStatistics(BookCopy.class.getName()).getLoadCount())
                .isZero();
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
