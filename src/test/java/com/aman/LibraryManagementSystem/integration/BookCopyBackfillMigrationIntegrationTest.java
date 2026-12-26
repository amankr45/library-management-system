package com.aman.LibraryManagementSystem.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.aman.LibraryManagementSystem.LibraryApplication;
import com.aman.LibraryManagementSystem.TestcontainersConfiguration;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(classes = LibraryApplication.class)
@Import(TestcontainersConfiguration.class)
class BookCopyBackfillMigrationIntegrationTest {

    private static final Pattern BACKFILL_TABLE_DML_OR_QUERY =
            Pattern.compile(
                    "(?i)\\b(from|into|update|delete\\s+from)\\s+(public\\.)?(books|book_copies|book_issues)\\b");

    @Autowired private DataSource dataSource;

    @Autowired private JdbcTemplate jdbcTemplate;

    @Autowired private PostgreSQLContainer postgresContainer;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute(
                "TRUNCATE TABLE fines, book_issues, book_copies, books, members RESTART IDENTITY CASCADE");
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.execute(
                "TRUNCATE TABLE fines, book_issues, book_copies, books, members RESTART IDENTITY CASCADE");
    }

    @Test
    void shouldApplyV8CleanlyOnLegacyDatabaseAndBeIdempotent() throws Exception {
        String schema = "legacy_v7_upgrade";
        jdbcTemplate.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        jdbcTemplate.execute("CREATE SCHEMA " + schema);

        try {
            // Migrate legacy schema up to V7 (before V8 backfill & indexes)
            Flyway.configure()
                    .dataSource(dataSource)
                    .schemas(schema)
                    .defaultSchema(schema)
                    .locations("classpath:db/migration")
                    .target("7")
                    .load()
                    .migrate();

            // Allow nullable books.status in legacy schema to verify COALESCE fallback to AVAILABLE
            jdbcTemplate.execute(
                    "ALTER TABLE " + schema + ".books ALTER COLUMN status DROP NOT NULL");

            // Seed legacy data:
            // Book 1: unbacked, ISSUED, has 1 unlinked issue
            // Book 2: unbacked, RESERVED, no issues
            // Book 3: already backed with 2 copies (id 100 and 101), has 1 unlinked issue + 1
            // linked
            // Book 4: unbacked, NULL status (should fallback to AVAILABLE)
            jdbcTemplate.execute(
                    """
                    INSERT INTO legacy_v7_upgrade.books (id, title, author, isbn, category, status)
                    VALUES
                        (1, 'Legacy Issued Book', 'Author One', '080442957X', 'HISTORY', 'ISSUED'),
                        (2, 'Legacy Reserved Book', 'Author Two', '9780134685991', 'PROGRAMMING', 'RESERVED'),
                        (3, 'Already Backed Book', 'Author Three', '9780132350884', 'PROGRAMMING', 'AVAILABLE'),
                        (4, 'Legacy Null Status Book', 'Author Four', '9780201633610', 'SCIENCE', NULL);

                    INSERT INTO legacy_v7_upgrade.members (id, name, email, phone, membership_type, status)
                    VALUES (1, 'Legacy Member', 'legacy@test.com', '9000000001', 'STUDENT', 'ACTIVE');

                    INSERT INTO legacy_v7_upgrade.book_copies (id, book_id, barcode, status, version)
                    VALUES
                        (100, 3, '9780132350884-1', 'AVAILABLE', 0),
                        (101, 3, '9780132350884-2', 'ISSUED', 0);

                    SELECT setval('legacy_v7_upgrade.book_copy_seq', 101, true);

                    INSERT INTO legacy_v7_upgrade.book_issues (
                        id, book_id, book_copy_id, member_id, issue_date, due_date, return_date,
                        issue_status, overdue_days, fine_amount, fine_paid, renewal_count)
                    VALUES
                        (10, 1, NULL, 1, CURRENT_DATE - 3, CURRENT_DATE + 11, NULL, 'ISSUED', 0, 0.00, false, 0),
                        (11, 3, NULL, 1, CURRENT_DATE - 2, CURRENT_DATE + 12, NULL, 'ISSUED', 0, 0.00, false, 0),
                        (12, 3, 101, 1, CURRENT_DATE - 1, CURRENT_DATE + 13, NULL, 'ISSUED', 0, 0.00, false, 0);
                    """);

            // Upgrade schema to V8 via Flyway
            Flyway.configure()
                    .dataSource(dataSource)
                    .schemas(schema)
                    .defaultSchema(schema)
                    .locations("classpath:db/migration")
                    .load()
                    .migrate();

            // Verify Book 1 got 1 legacy copy with ISSUED status and collision-safe barcode
            Map<String, Object> book1Copy =
                    jdbcTemplate.queryForMap(
                            "SELECT id, barcode, status, version FROM "
                                    + schema
                                    + ".book_copies WHERE book_id = 1");
            Long book1CopyId = ((Number) book1Copy.get("id")).longValue();
            assertThat(book1Copy.get("status")).isEqualTo("ISSUED");
            assertThat(book1Copy.get("barcode")).isEqualTo("LEGACY-080442957X-" + book1CopyId);
            assertThat(((Number) book1Copy.get("version")).longValue()).isZero();

            // Verify Book 2 got 1 legacy copy with RESERVED status
            Map<String, Object> book2Copy =
                    jdbcTemplate.queryForMap(
                            "SELECT id, barcode, status FROM "
                                    + schema
                                    + ".book_copies WHERE book_id = 2");
            Long book2CopyId = ((Number) book2Copy.get("id")).longValue();
            assertThat(book2Copy.get("status")).isEqualTo("RESERVED");
            assertThat(book2Copy.get("barcode")).isEqualTo("LEGACY-9780134685991-" + book2CopyId);

            // Verify Book 3 kept only its 2 original copies
            Integer book3CopyCount =
                    jdbcTemplate.queryForObject(
                            "SELECT count(*) FROM " + schema + ".book_copies WHERE book_id = 3",
                            Integer.class);
            assertThat(book3CopyCount).isEqualTo(2);

            // Verify Book 4 (null status) fell back to AVAILABLE
            Map<String, Object> book4Copy =
                    jdbcTemplate.queryForMap(
                            "SELECT id, barcode, status FROM "
                                    + schema
                                    + ".book_copies WHERE book_id = 4");
            Long book4CopyId = ((Number) book4Copy.get("id")).longValue();
            assertThat(book4Copy.get("status")).isEqualTo("AVAILABLE");
            assertThat(book4Copy.get("barcode")).isEqualTo("LEGACY-9780201633610-" + book4CopyId);

            // Verify unlinked issues linked to lowest book_copies.id and linked issue preserved
            Long issue10CopyId =
                    jdbcTemplate.queryForObject(
                            "SELECT book_copy_id FROM " + schema + ".book_issues WHERE id = 10",
                            Long.class);
            Long issue11CopyId =
                    jdbcTemplate.queryForObject(
                            "SELECT book_copy_id FROM " + schema + ".book_issues WHERE id = 11",
                            Long.class);
            Long issue12CopyId =
                    jdbcTemplate.queryForObject(
                            "SELECT book_copy_id FROM " + schema + ".book_issues WHERE id = 12",
                            Long.class);
            assertThat(issue10CopyId).isEqualTo(book1CopyId);
            assertThat(issue11CopyId).isEqualTo(100L);
            assertThat(issue12CopyId).isEqualTo(101L);

            // Re-run V8 SQL script directly against the upgraded schema to verify idempotency
            ClassPathResource migrationSql =
                    new ClassPathResource(
                            "db/migration/V8__backfill_book_copies_and_add_indexes.sql");
            try (Connection connection = dataSource.getConnection();
                    Statement stmt = connection.createStatement()) {
                stmt.execute("SET search_path TO " + schema);
                try {
                    ScriptUtils.executeSqlScript(connection, migrationSql);
                } finally {
                    stmt.execute("RESET search_path");
                }
            }

            Integer totalCopiesAfterRerun =
                    jdbcTemplate.queryForObject(
                            "SELECT count(*) FROM " + schema + ".book_copies", Integer.class);
            assertThat(totalCopiesAfterRerun).isEqualTo(5);
            assertThat(
                            jdbcTemplate.queryForObject(
                                    "SELECT book_copy_id FROM "
                                            + schema
                                            + ".book_issues WHERE id = 10",
                                    Long.class))
                    .isEqualTo(book1CopyId);
            assertThat(
                            jdbcTemplate.queryForObject(
                                    "SELECT book_copy_id FROM "
                                            + schema
                                            + ".book_issues WHERE id = 11",
                                    Long.class))
                    .isEqualTo(100L);
            assertThat(
                            jdbcTemplate.queryForObject(
                                    "SELECT book_copy_id FROM "
                                            + schema
                                            + ".book_issues WHERE id = 12",
                                    Long.class))
                    .isEqualTo(101L);
        } finally {
            jdbcTemplate.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }

    @Test
    void shouldInstallForeignKeyIndexesAndUseIndexScansOnPopulatedTables() {
        List<String> installedIndexes =
                jdbcTemplate.queryForList(
                        """
                        SELECT indexname
                        FROM pg_indexes
                        WHERE schemaname = 'public'
                          AND indexname IN ('idx_book_copies_book_id', 'idx_book_issues_book_copy_id')
                        ORDER BY indexname
                        """,
                        String.class);
        assertThat(installedIndexes)
                .containsExactly("idx_book_copies_book_id", "idx_book_issues_book_copy_id");

        // Seed 5,000 books, copies, and issues so PostgreSQL planner prefers index scans
        jdbcTemplate.execute(
                """
                INSERT INTO books (id, title, author, isbn, category, status)
                SELECT
                    g,
                    'Indexed Book ' || g,
                    'Author ' || (g % 200),
                    '978300' || lpad(g::text, 7, '0'),
                    'PROGRAMMING',
                    'AVAILABLE'
                FROM generate_series(1, 5000) AS g;

                INSERT INTO book_copies (id, book_id, barcode, status, version)
                SELECT
                    g,
                    g,
                    'BC-978300' || lpad(g::text, 7, '0') || '-1',
                    'AVAILABLE',
                    0
                FROM generate_series(1, 5000) AS g;

                INSERT INTO members (id, name, email, phone, membership_type, status)
                VALUES (1, 'Index Test Member', 'index@test.com', '9000000099', 'STUDENT', 'ACTIVE');

                INSERT INTO book_issues (
                    id, book_id, book_copy_id, member_id, issue_date, due_date, return_date,
                    issue_status, overdue_days, fine_amount, fine_paid, renewal_count)
                SELECT
                    g,
                    g,
                    g,
                    1,
                    CURRENT_DATE - 1,
                    CURRENT_DATE + 13,
                    NULL,
                    'ISSUED',
                    0,
                    0.00,
                    false,
                    0
                FROM generate_series(1, 5000) AS g;
                """);

        jdbcTemplate.execute("VACUUM ANALYZE book_copies, book_issues");

        String copyLookupPlan =
                String.join(
                        "\n",
                        jdbcTemplate.queryForList(
                                """
                                EXPLAIN (ANALYZE, BUFFERS)
                                SELECT id, book_id, barcode, status
                                FROM book_copies
                                WHERE book_id = ?
                                ORDER BY id ASC
                                """,
                                String.class,
                                2500L));
        assertThat(copyLookupPlan)
                .as("book_copies lookup by book_id should use index scan:\n%s", copyLookupPlan)
                .contains("idx_book_copies_book_id")
                .doesNotContain("Seq Scan");

        String issueLookupPlan =
                String.join(
                        "\n",
                        jdbcTemplate.queryForList(
                                """
                                EXPLAIN (ANALYZE, BUFFERS)
                                SELECT id, book_copy_id, issue_date
                                FROM book_issues
                                WHERE book_copy_id = ?
                                """,
                                String.class,
                                2500L));
        assertThat(issueLookupPlan)
                .as(
                        "book_issues lookup by book_copy_id should use index scan:\n%s",
                        issueLookupPlan)
                .contains("idx_book_issues_book_copy_id")
                .doesNotContain("Seq Scan");
    }

    @Test
    void shouldExecuteZeroBackfillQueriesOnSteadyStateRestart() {
        // Populate already-migrated database with books, copies, and issues
        jdbcTemplate.execute(
                """
                INSERT INTO books (id, title, author, isbn, category, status)
                VALUES (1, 'Steady State Book', 'Author Steady', '9780134685991', 'PROGRAMMING', 'AVAILABLE');

                INSERT INTO book_copies (id, book_id, barcode, status, version)
                VALUES (1, 1, 'LEGACY-9780134685991-1', 'AVAILABLE', 0);

                INSERT INTO members (id, name, email, phone, membership_type, status)
                VALUES (1, 'Steady Member', 'steady@test.com', '9000000010', 'STUDENT', 'ACTIVE');

                INSERT INTO book_issues (
                    id, book_id, book_copy_id, member_id, issue_date, due_date, return_date,
                    issue_status, overdue_days, fine_amount, fine_paid, renewal_count)
                VALUES (1, 1, 1, 1, CURRENT_DATE, CURRENT_DATE + 14, NULL, 'ISSUED', 0, 0.00, false, 0);
                """);

        StartupSqlRecorder.clear();
        try (ConfigurableApplicationContext restartedContext =
                new SpringApplicationBuilder(LibraryApplication.class, StartupSqlRecorder.class)
                        .web(WebApplicationType.NONE)
                        .properties(
                                "spring.datasource.url=" + postgresContainer.getJdbcUrl(),
                                "spring.datasource.username=" + postgresContainer.getUsername(),
                                "spring.datasource.password=" + postgresContainer.getPassword(),
                                "spring.jpa.hibernate.ddl-auto=validate",
                                "spring.flyway.enabled=true")
                        .run()) {
            assertThat(restartedContext.isRunning()).isTrue();
            List<String> backfillQueries =
                    StartupSqlRecorder.recordedSql().stream()
                            .filter(sql -> BACKFILL_TABLE_DML_OR_QUERY.matcher(sql).find())
                            .toList();
            assertThat(backfillQueries)
                    .as(
                            "Steady-state restart should execute zero queries against books, "
                                    + "book_copies, or book_issues")
                    .isEmpty();
        } finally {
            StartupSqlRecorder.clear();
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class StartupSqlRecorder {

        private static final List<String> RECORDED_SQL = new CopyOnWriteArrayList<>();

        static void clear() {
            RECORDED_SQL.clear();
        }

        static List<String> recordedSql() {
            return List.copyOf(RECORDED_SQL);
        }

        @Bean
        static BeanPostProcessor recordingDataSourcePostProcessor() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName)
                        throws BeansException {
                    if (bean instanceof DataSource ds) {
                        return wrapDataSource(ds);
                    }
                    return bean;
                }
            };
        }

        private static DataSource wrapDataSource(DataSource delegate) {
            return (DataSource)
                    Proxy.newProxyInstance(
                            DataSource.class.getClassLoader(),
                            new Class<?>[] {DataSource.class},
                            (proxy, method, args) -> {
                                Object result = method.invoke(delegate, args);
                                if ("getConnection".equals(method.getName())
                                        && result instanceof Connection conn) {
                                    return wrapConnection(conn);
                                }
                                return result;
                            });
        }

        private static Connection wrapConnection(Connection delegate) {
            return (Connection)
                    Proxy.newProxyInstance(
                            Connection.class.getClassLoader(),
                            new Class<?>[] {Connection.class},
                            (proxy, method, args) -> {
                                if (("prepareStatement".equals(method.getName())
                                                || "prepareCall".equals(method.getName()))
                                        && args != null
                                        && args.length > 0
                                        && args[0] instanceof String sql) {
                                    RECORDED_SQL.add(sql);
                                }
                                Object result = method.invoke(delegate, args);
                                if ("createStatement".equals(method.getName())
                                        && result instanceof Statement stmt) {
                                    return wrapStatement(stmt);
                                }
                                return result;
                            });
        }

        private static Statement wrapStatement(Statement delegate) {
            return (Statement)
                    Proxy.newProxyInstance(
                            Statement.class.getClassLoader(),
                            new Class<?>[] {Statement.class},
                            (proxy, method, args) -> {
                                if (method.getName().startsWith("execute")
                                        && args != null
                                        && args.length > 0
                                        && args[0] instanceof String sql) {
                                    RECORDED_SQL.add(sql);
                                }
                                return method.invoke(delegate, args);
                            });
        }
    }
}
