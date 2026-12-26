package com.aman.LibraryManagementSystem.service.impl;

import com.aman.LibraryManagementSystem.config.IsbnLookupConfig;
import com.aman.LibraryManagementSystem.dto.request.BookRequest;
import com.aman.LibraryManagementSystem.dto.response.BookIsbnLookupResponse;
import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.exception.book.InvalidIsbnException;
import com.aman.LibraryManagementSystem.exception.book.IsbnLookupUpstreamException;
import com.aman.LibraryManagementSystem.exception.book.IsbnMetadataNotFoundException;
import com.aman.LibraryManagementSystem.repository.BookRepository;
import com.aman.LibraryManagementSystem.service.IsbnLookupService;
import com.aman.LibraryManagementSystem.util.InputSanitizer;
import com.aman.LibraryManagementSystem.validation.IsbnValidator;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;

@Service
public class OpenLibraryIsbnLookupService implements IsbnLookupService {

    public static final String SOURCE_OPEN_LIBRARY = "OPEN_LIBRARY";

    private static final Logger LOG = LoggerFactory.getLogger(OpenLibraryIsbnLookupService.class);

    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_AUTHOR_LENGTH = 100;
    private static final int MIN_AUTHOR_LENGTH = 2;

    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}]");
    private static final Pattern DISALLOWED_AUTHOR_CHARS = Pattern.compile("[^\\p{L}\\p{M} .',-]");
    private static final Pattern AUTHOR_VALID_PATTERN = Pattern.compile(BookRequest.AUTHOR_PATTERN);
    private static final Pattern FOUR_DIGIT_YEAR_PATTERN =
            Pattern.compile("\\b(1\\d{3}|20\\d{2})\\b");

    private static final List<String> PROGRAMMING_KEYWORDS =
            List.of(
                    "programming",
                    "computer science",
                    "software engineering",
                    "software development",
                    "computer software",
                    "algorithms",
                    "data structures",
                    "web development",
                    "agile software",
                    "object-oriented",
                    "functional programming",
                    "refactoring",
                    "design patterns",
                    "compilers",
                    "operating systems",
                    "databases",
                    "java (computer program language)",
                    "python (computer program language)",
                    "javascript");

    private static final List<String> BIOGRAPHY_KEYWORDS =
            List.of(
                    "biography",
                    "biographies",
                    "autobiography",
                    "autobiographies",
                    "memoir",
                    "memoirs");

    private static final List<String> SELF_HELP_KEYWORDS =
            List.of(
                    "self-help",
                    "self help",
                    "self-improvement",
                    "personal development",
                    "self-actualization",
                    "time management",
                    "habit",
                    "habits",
                    "productivity",
                    "mindfulness");

    private static final List<String> HISTORY_KEYWORDS =
            List.of(
                    "history",
                    "world war",
                    "ancient civilizations",
                    "medieval",
                    "archaeology",
                    "historical");

    private static final List<String> SCIENCE_KEYWORDS =
            List.of(
                    "science",
                    "physics",
                    "chemistry",
                    "biology",
                    "astronomy",
                    "astrophysics",
                    "mathematics",
                    "genetics",
                    "neuroscience",
                    "ecology",
                    "geology",
                    "quantum",
                    "evolution",
                    "natural history");

    private static final List<String> FICTION_KEYWORDS =
            List.of(
                    "fiction",
                    "novels",
                    "novel",
                    "science fiction",
                    "fantasy",
                    "mystery",
                    "thriller",
                    "detective",
                    "short stories");

    private final BookRepository bookRepository;
    private final RestClient restClient;

    public OpenLibraryIsbnLookupService(
            BookRepository bookRepository,
            @Qualifier(IsbnLookupConfig.OPEN_LIBRARY_REST_CLIENT) RestClient restClient) {
        this.bookRepository = bookRepository;
        this.restClient = restClient;
    }

    @Override
    public BookIsbnLookupResponse lookupByIsbn(String rawIsbn) {
        if (!IsbnValidator.isValidIsbn(rawIsbn)) {
            throw new InvalidIsbnException("Invalid ISBN: " + rawIsbn);
        }

        String normalizedIsbn = InputSanitizer.normalizeIsbn(rawIsbn);
        Optional<Book> existingBook = bookRepository.findByIsbn(normalizedIsbn);

        JsonNode bookNode = fetchOpenLibraryRecord(normalizedIsbn);

        String title = sanitizeTitle(extractText(bookNode, "title"));
        String author = extractAndSanitizeAuthors(bookNode);
        BookCategory suggestedCategory = mapSuggestedCategory(extractSubjects(bookNode));
        String publisher = extractFirstPublisher(bookNode);
        Integer publishYear = extractPublishYear(extractText(bookNode, "publish_date"));

        return new BookIsbnLookupResponse(
                normalizedIsbn,
                title,
                author,
                suggestedCategory,
                publisher,
                publishYear,
                existingBook.isPresent(),
                existingBook.map(Book::getId).orElse(null),
                SOURCE_OPEN_LIBRARY);
    }

    private JsonNode fetchOpenLibraryRecord(String normalizedIsbn) {
        String bibKey = "ISBN:" + normalizedIsbn;
        JsonNode root;
        try {
            root =
                    restClient
                            .get()
                            .uri(
                                    uriBuilder ->
                                            uriBuilder
                                                    .path("/api/books")
                                                    .queryParam("bibkeys", bibKey)
                                                    .queryParam("format", "json")
                                                    .queryParam("jscmd", "data")
                                                    .build())
                            .retrieve()
                            .body(JsonNode.class);
        } catch (RestClientResponseException ex) {
            int statusCode = ex.getStatusCode().value();
            if (statusCode == HttpStatus.NOT_FOUND.value()) {
                throw new IsbnMetadataNotFoundException(normalizedIsbn);
            }
            if (statusCode == HttpStatus.GATEWAY_TIMEOUT.value()) {
                LOG.warn("Open Library lookup timed out with HTTP 504 for ISBN {}", normalizedIsbn);
                throw new IsbnLookupUpstreamException(
                        HttpStatus.GATEWAY_TIMEOUT, "Open Library metadata lookup timed out.");
            }
            LOG.warn(
                    "Open Library lookup failed with HTTP {} for ISBN {}",
                    statusCode,
                    normalizedIsbn);
            throw new IsbnLookupUpstreamException(
                    HttpStatus.BAD_GATEWAY, "Failed to retrieve metadata from Open Library.");
        } catch (ResourceAccessException ex) {
            if (isTimeoutException(ex)) {
                LOG.warn("Open Library lookup timed out for ISBN {}", normalizedIsbn, ex);
                throw new IsbnLookupUpstreamException(
                        HttpStatus.GATEWAY_TIMEOUT, "Open Library metadata lookup timed out.");
            }
            LOG.warn("Open Library lookup transport error for ISBN {}", normalizedIsbn, ex);
            throw new IsbnLookupUpstreamException(
                    HttpStatus.BAD_GATEWAY, "Unable to reach Open Library metadata service.");
        } catch (RestClientException ex) {
            LOG.warn(
                    "Open Library lookup returned unreadable response for ISBN {}",
                    normalizedIsbn,
                    ex);
            throw new IsbnLookupUpstreamException(
                    HttpStatus.BAD_GATEWAY, "Invalid response received from Open Library.");
        }

        if (root == null || !root.isObject()) {
            throw new IsbnMetadataNotFoundException(normalizedIsbn);
        }

        JsonNode record = root.get(bibKey);
        if (record == null || !record.isObject() || record.isEmpty()) {
            throw new IsbnMetadataNotFoundException(normalizedIsbn);
        }

        return record;
    }

    private boolean isTimeoutException(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof SocketTimeoutException
                    || current instanceof HttpTimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private String extractText(JsonNode node, String fieldName) {
        if (node == null) {
            return null;
        }
        JsonNode field = node.get(fieldName);
        if (field == null || !field.isString()) {
            return null;
        }
        return field.asString();
    }

    private String extractAndSanitizeAuthors(JsonNode bookNode) {
        List<String> cleanedAuthors = new ArrayList<>();
        JsonNode authorsNode = bookNode.get("authors");
        if (authorsNode != null && authorsNode.isArray()) {
            for (JsonNode authorEntry : authorsNode) {
                String rawName =
                        authorEntry.isString()
                                ? authorEntry.asString()
                                : extractText(authorEntry, "name");
                String cleaned = cleanSingleAuthor(rawName);
                if (cleaned != null) {
                    cleanedAuthors.add(cleaned);
                }
            }
        }

        if (cleanedAuthors.isEmpty()) {
            String byStatement = extractText(bookNode, "by_statement");
            String cleaned = cleanSingleAuthor(byStatement);
            if (cleaned != null) {
                cleanedAuthors.add(cleaned);
            }
        }

        if (cleanedAuthors.isEmpty()) {
            return null;
        }

        String joined = String.join(", ", cleanedAuthors);
        return finalizeAuthor(joined);
    }

    private String cleanSingleAuthor(String rawAuthor) {
        if (rawAuthor == null || rawAuthor.isBlank()) {
            return null;
        }
        String withoutInvalid = DISALLOWED_AUTHOR_CHARS.matcher(rawAuthor).replaceAll(" ");
        String sanitized = InputSanitizer.sanitize(withoutInvalid);
        if (sanitized == null || sanitized.isBlank()) {
            return null;
        }
        sanitized = sanitized.replaceAll("\\s+-+\\s+", " ");
        sanitized = sanitized.replaceAll("^[ ,.-]+|[ ,-]+$", "").trim();
        return sanitized.isBlank() ? null : sanitized;
    }

    private String finalizeAuthor(String author) {
        String sanitized = InputSanitizer.sanitize(author);
        if (sanitized == null || sanitized.isBlank()) {
            return null;
        }
        sanitized = sanitized.replaceAll("\\s*,\\s*", ", ").replaceAll("(,\\s*){2,}", ", ");
        if (sanitized.length() > MAX_AUTHOR_LENGTH) {
            sanitized = sanitized.substring(0, MAX_AUTHOR_LENGTH).trim();
            sanitized = sanitized.replaceAll("[,\\s-]+$", "").trim();
        }
        if (sanitized.length() < MIN_AUTHOR_LENGTH
                || !AUTHOR_VALID_PATTERN.matcher(sanitized).matches()) {
            return null;
        }
        return sanitized;
    }

    private String sanitizeTitle(String rawTitle) {
        if (rawTitle == null || rawTitle.isBlank()) {
            return null;
        }
        String withoutControl = CONTROL_CHARS.matcher(rawTitle).replaceAll(" ");
        String sanitized = InputSanitizer.sanitize(withoutControl);
        if (sanitized == null || sanitized.isBlank()) {
            return null;
        }
        if (sanitized.length() > MAX_TITLE_LENGTH) {
            sanitized = sanitized.substring(0, MAX_TITLE_LENGTH).trim();
        }
        return sanitized.isBlank() ? null : sanitized;
    }

    private String extractFirstPublisher(JsonNode bookNode) {
        JsonNode publishersNode = bookNode.get("publishers");
        if (publishersNode == null || !publishersNode.isArray()) {
            return null;
        }
        for (JsonNode publisherEntry : publishersNode) {
            String rawPublisher =
                    publisherEntry.isString()
                            ? publisherEntry.asString()
                            : extractText(publisherEntry, "name");
            if (rawPublisher != null && !rawPublisher.isBlank()) {
                String sanitized =
                        InputSanitizer.sanitize(
                                CONTROL_CHARS.matcher(rawPublisher).replaceAll(" "));
                if (sanitized != null && !sanitized.isBlank()) {
                    return sanitized;
                }
            }
        }
        return null;
    }

    private Integer extractPublishYear(String publishDate) {
        if (publishDate == null || publishDate.isBlank()) {
            return null;
        }
        Matcher matcher = FOUR_DIGIT_YEAR_PATTERN.matcher(publishDate);
        if (matcher.find()) {
            return Integer.parseInt(matcher.group(1));
        }
        return null;
    }

    private List<String> extractSubjects(JsonNode bookNode) {
        List<String> subjects = new ArrayList<>();
        JsonNode subjectsNode = bookNode.get("subjects");
        if (subjectsNode != null && subjectsNode.isArray()) {
            for (JsonNode subjectEntry : subjectsNode) {
                String rawSubject =
                        subjectEntry.isString()
                                ? subjectEntry.asString()
                                : extractText(subjectEntry, "name");
                if (rawSubject != null && !rawSubject.isBlank()) {
                    subjects.add(rawSubject.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        return subjects;
    }

    private BookCategory mapSuggestedCategory(List<String> subjects) {
        if (subjects == null || subjects.isEmpty()) {
            return null;
        }

        Map<BookCategory, Integer> scores = new EnumMap<>(BookCategory.class);
        for (String subject : subjects) {
            if (matchesAny(subject, PROGRAMMING_KEYWORDS)) {
                scores.merge(BookCategory.PROGRAMMING, 1, Integer::sum);
                continue;
            }
            if (matchesAny(subject, BIOGRAPHY_KEYWORDS)) {
                scores.merge(BookCategory.BIOGRAPHY, 1, Integer::sum);
                continue;
            }
            if (matchesAny(subject, SELF_HELP_KEYWORDS)) {
                scores.merge(BookCategory.SELF_HELP, 1, Integer::sum);
                continue;
            }
            if (!subject.contains("non-fiction")
                    && !subject.contains("nonfiction")
                    && matchesAny(subject, FICTION_KEYWORDS)) {
                scores.merge(BookCategory.FICTION, 1, Integer::sum);
                continue;
            }
            if (!subject.contains("natural history") && matchesAny(subject, HISTORY_KEYWORDS)) {
                scores.merge(BookCategory.HISTORY, 1, Integer::sum);
                continue;
            }
            if (!subject.contains("computer science")
                    && !subject.contains("science fiction")
                    && matchesAny(subject, SCIENCE_KEYWORDS)) {
                scores.merge(BookCategory.SCIENCE, 1, Integer::sum);
            }
        }

        BookCategory bestCategory = null;
        int bestScore = 0;
        boolean tie = false;
        for (Map.Entry<BookCategory, Integer> entry : scores.entrySet()) {
            int score = entry.getValue();
            if (score > bestScore) {
                bestScore = score;
                bestCategory = entry.getKey();
                tie = false;
            } else if (score == bestScore && score > 0) {
                tie = true;
            }
        }

        return tie ? null : bestCategory;
    }

    private boolean matchesAny(String subject, List<String> keywords) {
        for (String keyword : keywords) {
            if (containsWholeTerm(subject, keyword)) {
                return true;
            }
        }
        return false;
    }

    private boolean containsWholeTerm(String text, String term) {
        int index = text.indexOf(term);
        while (index >= 0) {
            boolean startOk = index == 0 || !Character.isLetterOrDigit(text.charAt(index - 1));
            int end = index + term.length();
            boolean endOk = end == text.length() || !Character.isLetterOrDigit(text.charAt(end));
            if (startOk && endOk) {
                return true;
            }
            index = text.indexOf(term, index + 1);
        }
        return false;
    }
}
