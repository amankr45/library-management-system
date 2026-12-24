package com.aman.LibraryManagementSystem.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class BookSearchIntegrationTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private BookRepository bookRepository;

    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("TRUNCATE TABLE book_issues, books RESTART IDENTITY CASCADE");
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.execute("TRUNCATE TABLE book_issues, books RESTART IDENTITY CASCADE");
    }

    @Test
    void shouldHavePgTrgmExtensionAndFunctionalGinIndexesInstalled() {
        Integer extensionCount =
                jdbcTemplate.queryForObject(
                        "SELECT count(*) FROM pg_extension WHERE extname = 'pg_trgm'",
                        Integer.class);
        assertThat(extensionCount).isEqualTo(1);

        List<String> indexDefinitions =
                jdbcTemplate.queryForList(
                        """
                SELECT indexdef
                FROM pg_indexes
                WHERE schemaname = 'public'
                  AND tablename = 'books'
                  AND indexname IN ('idx_books_title_trgm', 'idx_books_author_trgm', 'idx_books_isbn_trgm')
                ORDER BY indexname
                """,
                        String.class);

        assertThat(indexDefinitions).hasSize(3);
        assertThat(indexDefinitions.get(0))
                .containsIgnoringCase("USING gin")
                .containsIgnoringCase("lower((author)::text) gin_trgm_ops");
        assertThat(indexDefinitions.get(1))
                .containsIgnoringCase("USING gin")
                .containsIgnoringCase("lower((isbn)::text) gin_trgm_ops");
        assertThat(indexDefinitions.get(2))
                .containsIgnoringCase("USING gin")
                .containsIgnoringCase("lower((title)::text) gin_trgm_ops");
    }

    @Test
    void shouldSearchByPartialTitleAuthorAndIsbnWithFiltersAndSorting() throws Exception {
        Book cleanCode =
                bookRepository.save(
                        new Book(
                                "Clean Code",
                                "Robert C. Martin",
                                "9780132350884",
                                BookCategory.PROGRAMMING));

        Book cleanArch =
                new Book(
                        "Clean Architecture",
                        "Robert C. Martin",
                        "9780134494166",
                        BookCategory.PROGRAMMING);
        cleanArch.setStatus(BookStatus.ISSUED);
        bookRepository.save(cleanArch);

        bookRepository.save(
                new Book(
                        "Effective Java",
                        "Joshua Bloch",
                        "9780134685991",
                        BookCategory.PROGRAMMING));

        bookRepository.save(
                new Book("The Martian", "Andy Weir", "9780804139021", BookCategory.SCIENCE));

        // Partial title match (case-insensitive leading wildcard)
        mockMvc.perform(
                        get("/books")
                                .with(jwt())
                                .param("search", "ARCH")
                                .param("page", "0")
                                .param("size", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Clean Architecture"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(12))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.last").value(true));

        // Partial author match with sorting
        mockMvc.perform(
                        get("/books")
                                .with(jwt())
                                .param("search", "mart")
                                .param("sort", "title,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].title").value("The Martian"))
                .andExpect(jsonPath("$.content[1].title").value("Clean Code"))
                .andExpect(jsonPath("$.content[2].title").value("Clean Architecture"));

        // Partial ISBN match
        mockMvc.perform(get("/books").with(jwt()).param("search", "46859"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Effective Java"));

        // Combined search + category + status filters
        mockMvc.perform(
                        get("/books")
                                .with(jwt())
                                .param("search", "clean")
                                .param("category", "PROGRAMMING")
                                .param("status", "AVAILABLE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(cleanCode.getId()))
                .andExpect(jsonPath("$.content[0].title").value("Clean Code"));

        // Short 2-character search term still works accurately
        mockMvc.perform(get("/books").with(jwt()).param("search", "ja"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Effective Java"));
    }

    @Test
    void shouldKeepSearchIndexesSynchronizedAcrossCreateUpdateAndDelete() throws Exception {
        // Create
        MvcResult createResult =
                mockMvc.perform(
                                post("/books")
                                        .with(jwt())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                {
                                  "title": "Designing Data-Intensive Applications",
                                  "author": "Martin Kleppmann",
                                  "isbn": "9781449373320",
                                  "category": "PROGRAMMING"
                                }
                                """))
                        .andExpect(status().isCreated())
                        .andReturn();

        Long createdId =
                com.fasterxml.jackson.databind.json.JsonMapper.builder()
                        .build()
                        .readTree(createResult.getResponse().getContentAsString())
                        .get("id")
                        .asLong();

        mockMvc.perform(get("/books").with(jwt()).param("search", "kleppmann"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(createdId));

        // Update
        mockMvc.perform(
                        put("/books/{id}", createdId)
                                .with(jwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                {
                                  "title": "Database Internals",
                                  "author": "Alex Petrov",
                                  "isbn": "9781492040347",
                                  "category": "PROGRAMMING"
                                }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/books").with(jwt()).param("search", "kleppmann"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(get("/books").with(jwt()).param("search", "petrov"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Database Internals"));

        // Delete
        mockMvc.perform(delete("/books/{id}", createdId).with(jwt()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/books").with(jwt()).param("search", "petrov"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void shouldUseBitmapIndexScansForDataAndCountQueriesOnPopulatedBooksTable() {
        // Seed 10,000 books so the PostgreSQL 16 planner prefers GIN index scans over Seq Scan
        jdbcTemplate.execute(
                """
                INSERT INTO books (id, title, author, isbn, category, status)
                SELECT
                    nextval('book_seq'),
                    'Catalogue Volume ' || g || ' Edition ' || (g % 97),
                    'Author Name ' || (g % 500) || ' Writer',
                    '978200' || lpad(g::text, 7, '0'),
                    (ARRAY['PROGRAMMING','FICTION','SCIENCE','HISTORY','BIOGRAPHY','SELF_HELP'])[1 + (g % 6)],
                    (ARRAY['AVAILABLE','ISSUED','RESERVED'])[1 + (g % 3)]
                FROM generate_series(1, 10000) AS g
                """);

        // Insert a couple of distinctive needle rows
        bookRepository.save(
                new Book(
                        "Quantum Cryptography Handbook",
                        "Ada Lovelace",
                        "9789998887771",
                        BookCategory.SCIENCE));

        jdbcTemplate.execute("VACUUM ANALYZE books");

        String pattern = "%cryptography%";

        List<String> dataPlanLines =
                jdbcTemplate.queryForList(
                        """
                EXPLAIN (ANALYZE, BUFFERS)
                SELECT b1_0.id, b1_0.author, b1_0.category, b1_0.isbn, b1_0.status, b1_0.title
                FROM books b1_0
                WHERE lower(b1_0.title) LIKE ? ESCAPE ''
                   OR lower(b1_0.author) LIKE ? ESCAPE ''
                   OR lower(b1_0.isbn) LIKE ? ESCAPE ''
                ORDER BY b1_0.id
                OFFSET 0 ROWS FETCH FIRST 12 ROWS ONLY
                """,
                        String.class,
                        pattern,
                        pattern,
                        pattern);

        String dataPlan = String.join("\n", dataPlanLines);
        assertThat(dataPlan)
                .as(
                        "Data query plan should use Bitmap Index Scan on trigram GIN indexes:\n%s",
                        dataPlan)
                .contains("Bitmap Index Scan")
                .contains("idx_books_title_trgm")
                .contains("idx_books_author_trgm")
                .contains("idx_books_isbn_trgm")
                .doesNotContain("Seq Scan");

        List<String> countPlanLines =
                jdbcTemplate.queryForList(
                        """
                EXPLAIN (ANALYZE, BUFFERS)
                SELECT count(b1_0.id)
                FROM books b1_0
                WHERE lower(b1_0.title) LIKE ? ESCAPE ''
                   OR lower(b1_0.author) LIKE ? ESCAPE ''
                   OR lower(b1_0.isbn) LIKE ? ESCAPE ''
                """,
                        String.class,
                        pattern,
                        pattern,
                        pattern);

        String countPlan = String.join("\n", countPlanLines);
        assertThat(countPlan)
                .as(
                        "Count query plan should use Bitmap Index Scan on trigram GIN indexes:\n%s",
                        countPlan)
                .contains("Bitmap Index Scan")
                .contains("idx_books_title_trgm")
                .contains("idx_books_author_trgm")
                .contains("idx_books_isbn_trgm")
                .doesNotContain("Seq Scan");
    }
}
