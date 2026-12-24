package com.aman.LibraryManagementSystem.repository;

import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.stereotype.Repository;

@Repository
public class BookSearchRepositoryImpl implements BookSearchRepository {

    private static final Map<String, String> SORT_COLUMN_ALLOWLIST =
            Map.of(
                    "id", "b.id",
                    "title", "b.title",
                    "author", "b.author",
                    "isbn", "b.isbn",
                    "category", "b.category",
                    "status", "b.status");

    private static final Pattern NON_TOKEN_CHARS = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern ISBN_CANDIDATE_CHARS =
            Pattern.compile("^[0-9][0-9\\-\\s]*[0-9Xx]?$");
    private static final Pattern EXACT_ISBN_PATTERN =
            Pattern.compile("^(\\d{13}|\\d{10}|\\d{9}[xX])$");

    @PersistenceContext private EntityManager entityManager;

    @Override
    public Page<Book> searchBooks(
            String search, BookCategory category, BookStatus status, Pageable pageable) {
        String orderByClause = buildOrderByClause(pageable.getSort());

        List<String> predicates = new ArrayList<>();
        Map<String, Object> parameters = new LinkedHashMap<>();

        if (search != null && !search.isBlank()) {
            String trimmed = search.trim();
            if (isIsbnQuery(trimmed)) {
                String normalizedIsbn = normalizeIsbnQuery(trimmed);
                if (isExactIsbn(normalizedIsbn)) {
                    predicates.add("lower(b.isbn) = :isbnExact");
                    parameters.put("isbnExact", normalizedIsbn);
                } else {
                    predicates.add("lower(b.isbn) LIKE :isbnPrefix ESCAPE '\\'");
                    parameters.put("isbnPrefix", escapeLike(normalizedIsbn) + "%");
                }
            } else {
                String tsQuery = buildPrefixTsQuery(trimmed);
                if (tsQuery.isEmpty()) {
                    return Page.empty(pageable);
                }
                predicates.add("b.search_vector @@ to_tsquery('english', :tsQuery)");
                parameters.put("tsQuery", tsQuery);
            }
        }

        if (category != null) {
            predicates.add("b.category = :category");
            parameters.put("category", category.name());
        }

        if (status != null) {
            predicates.add("b.status = :status");
            parameters.put("status", status.name());
        }

        String whereClause =
                predicates.isEmpty() ? "" : " WHERE " + String.join(" AND ", predicates);

        String selectSql =
                "SELECT b.id, b.title, b.author, b.isbn, b.category, b.status "
                        + "FROM books b"
                        + whereClause
                        + " ORDER BY "
                        + orderByClause;

        Query dataQuery = entityManager.createNativeQuery(selectSql, Book.class);
        parameters.forEach(dataQuery::setParameter);

        if (pageable.isPaged()) {
            dataQuery.setFirstResult((int) pageable.getOffset());
            dataQuery.setMaxResults(pageable.getPageSize());
        }

        @SuppressWarnings("unchecked")
        List<Book> content = dataQuery.getResultList();

        return PageableExecutionUtils.getPage(
                content,
                pageable,
                () -> {
                    String countSql = "SELECT count(b.id) FROM books b" + whereClause;
                    Query countQuery = entityManager.createNativeQuery(countSql);
                    parameters.forEach(countQuery::setParameter);
                    return ((Number) countQuery.getSingleResult()).longValue();
                });
    }

    static boolean isIsbnQuery(String trimmedSearch) {
        if (trimmedSearch == null || trimmedSearch.isBlank()) {
            return false;
        }
        if (!ISBN_CANDIDATE_CHARS.matcher(trimmedSearch).matches()) {
            return false;
        }
        String normalized = normalizeIsbnQuery(trimmedSearch);
        if (normalized.length() > 13) {
            return false;
        }
        if (EXACT_ISBN_PATTERN.matcher(normalized).matches()) {
            return true;
        }
        if (normalized.endsWith("x")) {
            return false;
        }
        return normalized.length() >= 5
                || (normalized.length() >= 3
                        && (normalized.startsWith("978") || normalized.startsWith("979")));
    }

    static boolean isExactIsbn(String normalizedIsbn) {
        return normalizedIsbn != null && EXACT_ISBN_PATTERN.matcher(normalizedIsbn).matches();
    }

    static String normalizeIsbnQuery(String trimmedSearch) {
        return trimmedSearch.replace("-", "").replace(" ", "").toLowerCase(Locale.ROOT);
    }

    static String buildPrefixTsQuery(String rawSearch) {
        if (rawSearch == null || rawSearch.isBlank()) {
            return "";
        }
        String[] rawTokens = NON_TOKEN_CHARS.split(rawSearch.trim());
        List<String> tokens = new ArrayList<>();
        for (String token : rawTokens) {
            if (!token.isEmpty()) {
                tokens.add(token.toLowerCase(Locale.ROOT) + ":*");
            }
        }
        return String.join(" & ", tokens);
    }

    static String buildOrderByClause(Sort sort) {
        if (sort == null || sort.isUnsorted()) {
            return "b.id ASC";
        }
        return sort.stream()
                .map(
                        order -> {
                            String column = SORT_COLUMN_ALLOWLIST.get(order.getProperty());
                            if (column == null) {
                                throw new IllegalArgumentException(
                                        "Invalid sort property: " + order.getProperty());
                            }
                            String direction = order.isAscending() ? "ASC" : "DESC";
                            return column + " " + direction;
                        })
                .collect(Collectors.joining(", "));
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
