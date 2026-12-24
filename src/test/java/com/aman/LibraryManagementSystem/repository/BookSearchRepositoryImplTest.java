package com.aman.LibraryManagementSystem.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

class BookSearchRepositoryImplTest {

    @Test
    void shouldDetectExactAndPrefixIsbnQueries() {
        assertThat(BookSearchRepositoryImpl.isIsbnQuery("9780132350884")).isTrue();
        assertThat(BookSearchRepositoryImpl.isIsbnQuery("978-0-13-235088-4")).isTrue();
        assertThat(BookSearchRepositoryImpl.isIsbnQuery("013235088X")).isTrue();
        assertThat(BookSearchRepositoryImpl.isIsbnQuery("978013")).isTrue();
        assertThat(BookSearchRepositoryImpl.isIsbnQuery("978")).isTrue();
        assertThat(BookSearchRepositoryImpl.isIsbnQuery("97910")).isTrue();

        assertThat(BookSearchRepositoryImpl.isExactIsbn("9780132350884")).isTrue();
        assertThat(BookSearchRepositoryImpl.isExactIsbn("013235088x")).isTrue();
        assertThat(BookSearchRepositoryImpl.isExactIsbn("978013")).isFalse();

        // Numeric book titles like "1984" or text queries should route to full-text search
        assertThat(BookSearchRepositoryImpl.isIsbnQuery("1984")).isFalse();
        assertThat(BookSearchRepositoryImpl.isIsbnQuery("martin clean")).isFalse();
        assertThat(BookSearchRepositoryImpl.isIsbnQuery("clean 2")).isFalse();
        assertThat(BookSearchRepositoryImpl.isIsbnQuery("")).isFalse();
    }

    @Test
    void shouldBuildSafePrefixTsQuery() {
        assertThat(BookSearchRepositoryImpl.buildPrefixTsQuery("martin clean"))
                .isEqualTo("martin:* & clean:*");
        assertThat(BookSearchRepositoryImpl.buildPrefixTsQuery("  Programming   Java! "))
                .isEqualTo("programming:* & java:*");
        assertThat(BookSearchRepositoryImpl.buildPrefixTsQuery("Robert C. Martin"))
                .isEqualTo("robert:* & c:* & martin:*");
        assertThat(BookSearchRepositoryImpl.buildPrefixTsQuery("!!! --- & | ()")).isEmpty();
    }

    @Test
    void shouldValidateSortPropertiesAgainstAllowlist() {
        assertThat(BookSearchRepositoryImpl.buildOrderByClause(Sort.unsorted()))
                .isEqualTo("b.id ASC");
        assertThat(
                        BookSearchRepositoryImpl.buildOrderByClause(
                                Sort.by(Sort.Order.desc("title"), Sort.Order.asc("author"))))
                .isEqualTo("b.title DESC, b.author ASC");

        assertThatThrownBy(
                        () ->
                                BookSearchRepositoryImpl.buildOrderByClause(
                                        Sort.by("title; DROP TABLE books")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid sort property");
    }
}
