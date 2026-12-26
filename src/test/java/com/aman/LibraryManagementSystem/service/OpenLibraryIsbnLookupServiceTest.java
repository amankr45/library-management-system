package com.aman.LibraryManagementSystem.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.aman.LibraryManagementSystem.config.IsbnLookupConfig;
import com.aman.LibraryManagementSystem.config.IsbnLookupProperties;
import com.aman.LibraryManagementSystem.dto.request.BookRequest;
import com.aman.LibraryManagementSystem.dto.response.BookIsbnLookupResponse;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.exception.book.InvalidIsbnException;
import com.aman.LibraryManagementSystem.exception.book.IsbnLookupUpstreamException;
import com.aman.LibraryManagementSystem.exception.book.IsbnMetadataNotFoundException;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import com.aman.LibraryManagementSystem.service.impl.OpenLibraryIsbnLookupService;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class OpenLibraryIsbnLookupServiceTest {

    private BookRepository bookRepository;
    private MockRestServiceServer mockServer;
    private OpenLibraryIsbnLookupService service;

    @BeforeEach
    void setUp() {
        bookRepository = mock(BookRepository.class);
        RestClient.Builder builder = RestClient.builder().baseUrl("https://openlibrary.org");
        mockServer = MockRestServiceServer.bindTo(builder).build();
        service = new OpenLibraryIsbnLookupService(bookRepository, builder.build());
    }

    @Test
    void shouldLookupValidIsbn13WithHyphensAndReturnMetadata() {
        when(bookRepository.findByIsbn("9780132350884")).thenReturn(Optional.empty());

        mockServer
                .expect(
                        requestTo(
                                "https://openlibrary.org/api/books?bibkeys=ISBN:9780132350884&format=json&jscmd=data"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(
                        withSuccess(
                                """
                                {
                                  "ISBN:9780132350884": {
                                    "title": "  Clean   Code  ",
                                    "authors": [
                                      { "name": "Robert C. Martin" }
                                    ],
                                    "publishers": [
                                      { "name": "Prentice Hall" }
                                    ],
                                    "publish_date": "Aug 01, 2008",
                                    "subjects": [
                                      { "name": "Computer programming" },
                                      { "name": "Agile software development" }
                                    ]
                                  }
                                }
                                """,
                                MediaType.APPLICATION_JSON));

        BookIsbnLookupResponse response = service.lookupByIsbn("978-0-13-235088-4");

        assertThat(response.getNormalizedIsbn()).isEqualTo("9780132350884");
        assertThat(response.getTitle()).isEqualTo("Clean Code");
        assertThat(response.getAuthor()).isEqualTo("Robert C. Martin");
        assertThat(response.getSuggestedCategory()).isEqualTo(BookCategory.PROGRAMMING);
        assertThat(response.getPublisher()).isEqualTo("Prentice Hall");
        assertThat(response.getPublishYear()).isEqualTo(2008);
        assertThat(response.isAlreadyInCatalog()).isFalse();
        assertThat(response.getExistingBookId()).isNull();
        assertThat(response.getSource()).isEqualTo("OPEN_LIBRARY");

        verify(bookRepository).findByIsbn("9780132350884");
        mockServer.verify();
    }

    @Test
    void shouldLookupValidIsbn10WithLowercaseXAndDetectLocalCatalogMatch() {
        Book existing =
                new Book(
                        "One Hundred Years of Solitude",
                        "Gabriel García Márquez",
                        "080442957X",
                        BookCategory.FICTION);
        ReflectionTestUtils.setField(existing, "id", 42L);
        when(bookRepository.findByIsbn("080442957X")).thenReturn(Optional.of(existing));

        mockServer
                .expect(
                        requestTo(
                                "https://openlibrary.org/api/books?bibkeys=ISBN:080442957X&format=json&jscmd=data"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(
                        withSuccess(
                                """
                                {
                                  "ISBN:080442957X": {
                                    "title": "One Hundred Years of Solitude",
                                    "authors": [
                                      { "name": "Gabriel García Márquez" }
                                    ],
                                    "publishers": [
                                      { "name": "Harper & Row" }
                                    ],
                                    "publish_date": "1970",
                                    "subjects": [
                                      { "name": "Literary Fiction" },
                                      { "name": "Novels" }
                                    ]
                                  }
                                }
                                """,
                                MediaType.APPLICATION_JSON));

        BookIsbnLookupResponse response = service.lookupByIsbn("0-8044-2957-x");

        assertThat(response.getNormalizedIsbn()).isEqualTo("080442957X");
        assertThat(response.isAlreadyInCatalog()).isTrue();
        assertThat(response.getExistingBookId()).isEqualTo(42L);
        assertThat(response.getSuggestedCategory()).isEqualTo(BookCategory.FICTION);
        assertThat(response.getPublishYear()).isEqualTo(1970);
        mockServer.verify();
    }

    @Test
    void shouldRejectInvalidIsbnWithoutCallingRepositoryOrHttp() {
        assertThatThrownBy(() -> service.lookupByIsbn("978-0-13-235088-5"))
                .isInstanceOf(InvalidIsbnException.class)
                .hasMessageContaining("Invalid ISBN");

        verifyNoInteractions(bookRepository);
        mockServer.verify();
    }

    @Test
    void shouldThrowNotFoundWhenOpenLibraryReturnsEmptyObject() {
        when(bookRepository.findByIsbn("9780132350884")).thenReturn(Optional.empty());

        mockServer
                .expect(
                        requestTo(
                                "https://openlibrary.org/api/books?bibkeys=ISBN:9780132350884&format=json&jscmd=data"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> service.lookupByIsbn("9780132350884"))
                .isInstanceOf(IsbnMetadataNotFoundException.class)
                .hasMessageContaining("9780132350884");

        mockServer.verify();
    }

    @Test
    void shouldThrowNotFoundWhenOpenLibraryReturnsHttp404() {
        when(bookRepository.findByIsbn("9780132350884")).thenReturn(Optional.empty());

        mockServer
                .expect(
                        requestTo(
                                "https://openlibrary.org/api/books?bibkeys=ISBN:9780132350884&format=json&jscmd=data"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> service.lookupByIsbn("9780132350884"))
                .isInstanceOf(IsbnMetadataNotFoundException.class);

        mockServer.verify();
    }

    @Test
    void shouldThrowBadGatewayWhenOpenLibraryReturns5xx() {
        when(bookRepository.findByIsbn("9780132350884")).thenReturn(Optional.empty());

        mockServer
                .expect(
                        requestTo(
                                "https://openlibrary.org/api/books?bibkeys=ISBN:9780132350884&format=json&jscmd=data"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> service.lookupByIsbn("9780132350884"))
                .isInstanceOf(IsbnLookupUpstreamException.class)
                .satisfies(
                        ex ->
                                assertThat(((IsbnLookupUpstreamException) ex).getStatus())
                                        .isEqualTo(HttpStatus.BAD_GATEWAY));

        mockServer.verify();
    }

    @Test
    void shouldSanitizeLongTitleAndDisallowedAuthorCharactersToMatchBookRequestLimits() {
        when(bookRepository.findByIsbn("9780132350884")).thenReturn(Optional.empty());

        String longTitle = "A".repeat(250);
        String longAuthor1 = "Erich Gamma (1961-) [Editor]";
        String longAuthor2 = "Richard Helm #2";
        String longAuthor3 = "Ralph Johnson & John Vlissides " + "B".repeat(80);

        String payload =
                """
                {
                  "ISBN:9780132350884": {
                    "title": "%s",
                    "authors": [
                      { "name": "%s" },
                      { "name": "%s" },
                      { "name": "%s" }
                    ],
                    "subjects": [
                      { "name": "General reference" },
                      { "name": "Non-fiction" }
                    ]
                  }
                }
                """
                        .formatted(longTitle, longAuthor1, longAuthor2, longAuthor3);

        mockServer
                .expect(
                        requestTo(
                                "https://openlibrary.org/api/books?bibkeys=ISBN:9780132350884&format=json&jscmd=data"))
                .andRespond(withSuccess(payload, MediaType.APPLICATION_JSON));

        BookIsbnLookupResponse response = service.lookupByIsbn("9780132350884");

        assertThat(response.getTitle()).hasSize(200);
        assertThat(response.getAuthor()).isNotNull();
        assertThat(response.getAuthor().length()).isLessThanOrEqualTo(100);
        assertThat(response.getAuthor()).matches(BookRequest.AUTHOR_PATTERN);
        assertThat(response.getAuthor()).startsWith("Erich Gamma Editor, Richard Helm");
        assertThat(response.getSuggestedCategory()).isNull();
        mockServer.verify();
    }

    @Test
    void shouldMapSubjectsConservativelyAcrossCategories() {
        assertCategoryForSubjects(
                BookCategory.SCIENCE,
                """
                [{ "name": "Astrophysics" }, { "name": "Cosmology" }]
                """);
        assertCategoryForSubjects(
                BookCategory.HISTORY,
                """
                [{ "name": "World War II" }, { "name": "European History" }]
                """);
        assertCategoryForSubjects(
                BookCategory.BIOGRAPHY,
                """
                [{ "name": "Autobiography" }, { "name": "Memoirs" }]
                """);
        assertCategoryForSubjects(
                BookCategory.SELF_HELP,
                """
                [{ "name": "Self-help" }, { "name": "Personal development" }]
                """);
        assertCategoryForSubjects(
                null,
                """
                [{ "name": "Cooking" }, { "name": "Gardening" }]
                """);
    }

    @Test
    void shouldEnforceReadTimeoutAndReturnGatewayTimeout() throws IOException {
        HttpServer slowServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        slowServer.setExecutor(Executors.newSingleThreadExecutor());
        slowServer.createContext(
                "/api/books",
                exchange -> {
                    try {
                        Thread.sleep(600);
                    } catch (InterruptedException ignore) {
                        Thread.currentThread().interrupt();
                    }
                    byte[] body = "{}".getBytes();
                    exchange.sendResponseHeaders(200, body.length);
                    exchange.getResponseBody().write(body);
                    exchange.close();
                });
        slowServer.start();

        try {
            String baseUrl = "http://127.0.0.1:" + slowServer.getAddress().getPort();
            IsbnLookupProperties properties =
                    new IsbnLookupProperties(
                            baseUrl, Duration.ofMillis(200), Duration.ofMillis(150));
            RestClient timeoutClient = new IsbnLookupConfig().openLibraryRestClient(properties);
            OpenLibraryIsbnLookupService timeoutService =
                    new OpenLibraryIsbnLookupService(bookRepository, timeoutClient);

            when(bookRepository.findByIsbn("9780132350884")).thenReturn(Optional.empty());

            long startNanos = System.nanoTime();
            assertThatThrownBy(() -> timeoutService.lookupByIsbn("9780132350884"))
                    .isInstanceOf(IsbnLookupUpstreamException.class)
                    .satisfies(
                            ex ->
                                    assertThat(((IsbnLookupUpstreamException) ex).getStatus())
                                            .isEqualTo(HttpStatus.GATEWAY_TIMEOUT));
            long elapsedMs = Duration.ofNanos(System.nanoTime() - startNanos).toMillis();
            assertThat(elapsedMs).isLessThan(1000L);
        } finally {
            slowServer.stop(0);
        }
    }

    private void assertCategoryForSubjects(BookCategory expected, String subjectsJson) {
        setUp();
        when(bookRepository.findByIsbn("9780132350884")).thenReturn(Optional.empty());
        mockServer
                .expect(
                        requestTo(
                                "https://openlibrary.org/api/books?bibkeys=ISBN:9780132350884&format=json&jscmd=data"))
                .andRespond(
                        withSuccess(
                                """
                                {
                                  "ISBN:9780132350884": {
                                    "title": "Sample Title",
                                    "authors": [{ "name": "Jane Doe" }],
                                    "subjects": %s
                                  }
                                }
                                """
                                        .formatted(subjectsJson),
                                MediaType.APPLICATION_JSON));

        BookIsbnLookupResponse response = service.lookupByIsbn("9780132350884");
        assertThat(response.getSuggestedCategory()).isEqualTo(expected);
        mockServer.verify();
    }
}
