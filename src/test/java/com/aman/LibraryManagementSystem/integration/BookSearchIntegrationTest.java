package com.aman.LibraryManagementSystem.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aman.LibraryManagementSystem.TestcontainersConfiguration;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.enums.Role;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class BookSearchIntegrationTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private BookRepository bookRepository;

    @Autowired private JdbcTemplate jdbcTemplate;

    private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor jwtWithRole(Role role) {
        return jwt().jwt(builder -> builder.claim("role", role.name()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("TRUNCATE TABLE book_issues, books RESTART IDENTITY CASCADE");
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.execute("TRUNCATE TABLE book_issues, books RESTART IDENTITY CASCADE");
    }

    @Test
    void shouldHaveStoredTsvectorColumnGinIndexAndIsbnBtreeIndexInstalled() {
        Map<String, Object> searchVectorCol =
                jdbcTemplate.queryForMap(
                        """
                SELECT data_type, is_generated
                FROM information_schema.columns
                WHERE table_schema = 'public'
                  AND table_name = 'books'
                  AND column_name = 'search_vector'
                """);
        assertThat(searchVectorCol.get("data_type")).isEqualTo("tsvector");
        assertThat(searchVectorCol.get("is_generated")).isEqualTo("ALWAYS");

        List<String> newIndexes =
                jdbcTemplate.queryForList(
                        """
                SELECT indexdef
                FROM pg_indexes
                WHERE schemaname = 'public'
                  AND tablename = 'books'
                  AND indexname IN ('idx_books_search_vector_gin', 'idx_books_isbn_prefix')
                ORDER BY indexname
                """,
                        String.class);
        assertThat(newIndexes).hasSize(2);
        assertThat(newIndexes.getFirst())
                .containsIgnoringCase("USING btree")
                .containsIgnoringCase("lower((isbn)::text) text_pattern_ops");
        assertThat(newIndexes.get(1))
                .containsIgnoringCase("USING gin")
                .containsIgnoringCase("search_vector");

        Integer oldTrgmIndexCount =
                jdbcTemplate.queryForObject(
                        """
                SELECT count(*)
                FROM pg_indexes
                WHERE schemaname = 'public'
                  AND tablename = 'books'
                  AND indexname IN ('idx_books_title_trgm', 'idx_books_author_trgm', 'idx_books_isbn_trgm')
                """,
                        Integer.class);
        assertThat(oldTrgmIndexCount).isZero();
    }

    @Test
    void shouldSupportMultiWordFullTextPrefixAndIsbnQueriesWithFiltersSortingAndPagination()
            throws Exception {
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
                        "Effective Java Programming",
                        "Joshua Bloch",
                        "9780134685991",
                        BookCategory.PROGRAMMING));

        bookRepository.save(
                new Book("The Martian", "Andy Weir", "9780804139021", BookCategory.SCIENCE));

        // Multi-word query across author and title in any order
        mockMvc.perform(
                        get("/books")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .param("search", "martin clean")
                                .param("sort", "title,asc")
                                .param("page", "0")
                                .param("size", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].title").value("Clean Architecture"))
                .andExpect(jsonPath("$.content[1].title").value("Clean Code"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(12))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.last").value(true));

        // Multi-word stemmed query in reversed order
        mockMvc.perform(
                        get("/books")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .param("search", "programming java"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Effective Java Programming"));

        // Word-prefix match (case-insensitive)
        mockMvc.perform(get("/books").with(jwtWithRole(Role.LIBRARIAN)).param("search", "ARCH"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Clean Architecture"));

        // Prefix match across title and author with descending sort
        mockMvc.perform(
                        get("/books")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .param("search", "mart")
                                .param("sort", "title,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].title").value("The Martian"))
                .andExpect(jsonPath("$.content[1].title").value("Clean Code"))
                .andExpect(jsonPath("$.content[2].title").value("Clean Architecture"));

        // Short 2-character prefix term
        mockMvc.perform(get("/books").with(jwtWithRole(Role.LIBRARIAN)).param("search", "ja"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Effective Java Programming"));

        // Mid-word substring must NOT match under tsvector full-text semantics
        mockMvc.perform(get("/books").with(jwtWithRole(Role.LIBRARIAN)).param("search", "ean"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        // Exact ISBN lookup (with and without hyphens)
        mockMvc.perform(
                        get("/books")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .param("search", "9780134685991"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Effective Java Programming"));

        mockMvc.perform(
                        get("/books")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .param("search", "978-013-4685991"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Effective Java Programming"));

        // Prefix ISBN lookup
        mockMvc.perform(
                        get("/books")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .param("search", "9780134")
                                .param("sort", "isbn,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].isbn").value("9780134494166"))
                .andExpect(jsonPath("$.content[1].isbn").value("9780134685991"));

        // Mid-ISBN substring must NOT match under prefix ISBN semantics
        mockMvc.perform(get("/books").with(jwtWithRole(Role.LIBRARIAN)).param("search", "46859"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        // Combined search + category + status filters
        mockMvc.perform(
                        get("/books")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .param("search", "clean")
                                .param("category", "PROGRAMMING")
                                .param("status", "AVAILABLE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(cleanCode.getId()))
                .andExpect(jsonPath("$.content[0].title").value("Clean Code"));

        // Pagination metadata across multiple pages
        mockMvc.perform(
                        get("/books")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .param("search", "mart")
                                .param("sort", "title,asc")
                                .param("page", "0")
                                .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.last").value(false));

        // Blank search returns all books
        mockMvc.perform(get("/books").with(jwtWithRole(Role.LIBRARIAN)).param("search", "   "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4));

        // Punctuation-only search returns empty page cleanly
        mockMvc.perform(get("/books").with(jwtWithRole(Role.LIBRARIAN)).param("search", "!!! ---"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        // Invalid sort property is rejected safely (SQL injection guardrail)
        mockMvc.perform(
                        get("/books")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .param("search", "clean")
                                .param("sort", "title;DROP TABLE books,asc"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldKeepSearchVectorSynchronizedAcrossCreateUpdateAndDelete() throws Exception {
        // Create
        MvcResult createResult =
                mockMvc.perform(
                                post("/books")
                                        .with(jwtWithRole(Role.LIBRARIAN))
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

        mockMvc.perform(
                        get("/books")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .param("search", "kleppmann designing"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(createdId));

        // Update
        mockMvc.perform(
                        put("/books/{id}", createdId)
                                .with(jwtWithRole(Role.LIBRARIAN))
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

        mockMvc.perform(
                        get("/books")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .param("search", "kleppmann"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(
                        get("/books")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .param("search", "petrov database"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Database Internals"));

        // Delete
        mockMvc.perform(delete("/books/{id}", createdId).with(jwtWithRole(Role.ADMIN)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/books").with(jwtWithRole(Role.LIBRARIAN)).param("search", "petrov"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void shouldUseGinAndBtreeIndexScansForDataAndCountQueriesOnPopulatedBooksTable() {
        // Seed 10,000 books so the PostgreSQL 16 planner prefers GIN and B-tree index scans over
        // Seq Scan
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

        bookRepository.save(
                new Book(
                        "Quantum Cryptography Handbook",
                        "Ada Lovelace",
                        "9789998887771",
                        BookCategory.SCIENCE));

        jdbcTemplate.execute("VACUUM ANALYZE books");

        // 1. Full-text search data query -> GIN index scan on idx_books_search_vector_gin
        String textDataPlan =
                String.join(
                        "\n",
                        jdbcTemplate.queryForList(
                                """
                EXPLAIN (ANALYZE, BUFFERS)
                SELECT b.id, b.title, b.author, b.isbn, b.category, b.status
                FROM books b
                WHERE b.search_vector @@ to_tsquery('english', ?)
                ORDER BY b.id ASC
                LIMIT 12 OFFSET 0
                """,
                                String.class,
                                "cryptography:* & lovelace:*"));
        assertThat(textDataPlan)
                .as("Full-text data query should use GIN index scan:\n%s", textDataPlan)
                .contains("idx_books_search_vector_gin")
                .doesNotContain("Seq Scan");

        // 2. Full-text search count query -> GIN index scan on idx_books_search_vector_gin
        String textCountPlan =
                String.join(
                        "\n",
                        jdbcTemplate.queryForList(
                                """
                EXPLAIN (ANALYZE, BUFFERS)
                SELECT count(b.id)
                FROM books b
                WHERE b.search_vector @@ to_tsquery('english', ?)
                """,
                                String.class,
                                "cryptography:* & lovelace:*"));
        assertThat(textCountPlan)
                .as("Full-text count query should use GIN index scan:\n%s", textCountPlan)
                .contains("idx_books_search_vector_gin")
                .doesNotContain("Seq Scan");

        // 3. Exact ISBN data query -> B-tree index scan on idx_books_isbn_prefix
        String exactIsbnDataPlan =
                String.join(
                        "\n",
                        jdbcTemplate.queryForList(
                                """
                EXPLAIN (ANALYZE, BUFFERS)
                SELECT b.id, b.title, b.author, b.isbn, b.category, b.status
                FROM books b
                WHERE lower(b.isbn) = ?
                ORDER BY b.id ASC
                LIMIT 12 OFFSET 0
                """,
                                String.class,
                                "9789998887771"));
        assertThat(exactIsbnDataPlan)
                .as("Exact ISBN data query should use B-tree index scan:\n%s", exactIsbnDataPlan)
                .contains("idx_books_isbn_prefix")
                .doesNotContain("Seq Scan");

        // 4. Prefix ISBN data & count queries -> B-tree index scan on idx_books_isbn_prefix
        String prefixIsbnDataPlan =
                String.join(
                        "\n",
                        jdbcTemplate.queryForList(
                                """
                EXPLAIN (ANALYZE, BUFFERS)
                SELECT b.id, b.title, b.author, b.isbn, b.category, b.status
                FROM books b
                WHERE lower(b.isbn) LIKE ? ESCAPE '\\'
                ORDER BY b.id ASC
                LIMIT 12 OFFSET 0
                """,
                                String.class,
                                "97899988%"));
        assertThat(prefixIsbnDataPlan)
                .as("Prefix ISBN data query should use B-tree index scan:\n%s", prefixIsbnDataPlan)
                .contains("idx_books_isbn_prefix")
                .doesNotContain("Seq Scan");

        String prefixIsbnCountPlan =
                String.join(
                        "\n",
                        jdbcTemplate.queryForList(
                                """
                EXPLAIN (ANALYZE, BUFFERS)
                SELECT count(b.id)
                FROM books b
                WHERE lower(b.isbn) LIKE ? ESCAPE '\\'
                """,
                                String.class,
                                "97899988%"));
        assertThat(prefixIsbnCountPlan)
                .as(
                        "Prefix ISBN count query should use B-tree index scan:\n%s",
                        prefixIsbnCountPlan)
                .contains("idx_books_isbn_prefix")
                .doesNotContain("Seq Scan");
    }
}
