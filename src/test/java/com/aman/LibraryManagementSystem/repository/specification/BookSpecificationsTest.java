package com.aman.LibraryManagementSystem.repository.specification;

import com.aman.LibraryManagementSystem.entity.Book;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.jpa.domain.Specification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookSpecificationsTest {

    @Mock
    private Root<Book> root;

    @Mock
    private CriteriaQuery<?> query;

    @Mock
    private CriteriaBuilder criteriaBuilder;

    @Test
    void shouldReturnNonNullUnrestrictedSpecificationWhenSearchIsNullOrBlank() {
        Specification<Book> nullSpec = BookSpecifications.search(null);
        Specification<Book> blankSpec = BookSpecifications.search("   ");

        assertThat(nullSpec).isNotNull();
        assertThat(blankSpec).isNotNull();
        assertThat(nullSpec.toPredicate(root, query, criteriaBuilder)).isNull();
        assertThat(blankSpec.toPredicate(root, query, criteriaBuilder)).isNull();

        verifyNoInteractions(root, query, criteriaBuilder);
    }

    @Test
    void shouldReturnNonNullUnrestrictedSpecificationWhenCategoryIsNull() {
        Specification<Book> specification = BookSpecifications.hasCategory(null);

        assertThat(specification).isNotNull();
        assertThat(specification.toPredicate(root, query, criteriaBuilder)).isNull();

        verifyNoInteractions(root, query, criteriaBuilder);
    }

    @Test
    void shouldReturnNonNullUnrestrictedSpecificationWhenStatusIsNull() {
        Specification<Book> specification = BookSpecifications.hasStatus(null);

        assertThat(specification).isNotNull();
        assertThat(specification.toPredicate(root, query, criteriaBuilder)).isNull();

        verifyNoInteractions(root, query, criteriaBuilder);
    }

    @Test
    void shouldCombineEmptyFiltersCleanlyWithSpecificationAllOf() {
        Specification<Book> combined = Specification.allOf(
                BookSpecifications.search(null),
                BookSpecifications.hasCategory(null),
                BookSpecifications.hasStatus(null)
        );

        assertThat(combined).isNotNull();
        assertThat(combined.toPredicate(root, query, criteriaBuilder)).isNull();

        verifyNoInteractions(root, query, criteriaBuilder);
    }

    @Test
    void shouldCombineUnrestrictedAndActiveFiltersWithSpecificationAllOf() {
        @SuppressWarnings("unchecked")
        Path<Object> categoryPath = mock(Path.class);
        Predicate categoryPredicate = mock(Predicate.class);

        when(root.get("category")).thenReturn(categoryPath);
        when(criteriaBuilder.equal(categoryPath, BookCategory.PROGRAMMING))
                .thenReturn(categoryPredicate);

        Specification<Book> combined = Specification.allOf(
                BookSpecifications.search("   "),
                BookSpecifications.hasCategory(BookCategory.PROGRAMMING),
                BookSpecifications.hasStatus(null)
        );

        Predicate predicate = combined.toPredicate(root, query, criteriaBuilder);

        assertThat(predicate).isSameAs(categoryPredicate);
        verify(criteriaBuilder).equal(categoryPath, BookCategory.PROGRAMMING);
    }

    @Test
    void shouldBuildSearchPredicateAcrossTitleAuthorAndIsbn() {
        @SuppressWarnings("unchecked")
        Path<String> titlePath = mock(Path.class);
        @SuppressWarnings("unchecked")
        Path<String> authorPath = mock(Path.class);
        @SuppressWarnings("unchecked")
        Path<String> isbnPath = mock(Path.class);
        @SuppressWarnings("unchecked")
        Expression<String> lowerTitle = mock(Expression.class);
        @SuppressWarnings("unchecked")
        Expression<String> lowerAuthor = mock(Expression.class);
        @SuppressWarnings("unchecked")
        Expression<String> lowerIsbn = mock(Expression.class);
        Predicate titleLike = mock(Predicate.class);
        Predicate authorLike = mock(Predicate.class);
        Predicate isbnLike = mock(Predicate.class);
        Predicate orPredicate = mock(Predicate.class);

        when(root.<String>get("title")).thenReturn(titlePath);
        when(root.<String>get("author")).thenReturn(authorPath);
        when(root.<String>get("isbn")).thenReturn(isbnPath);
        when(criteriaBuilder.lower(titlePath)).thenReturn(lowerTitle);
        when(criteriaBuilder.lower(authorPath)).thenReturn(lowerAuthor);
        when(criteriaBuilder.lower(isbnPath)).thenReturn(lowerIsbn);
        when(criteriaBuilder.like(lowerTitle, "%clean%")).thenReturn(titleLike);
        when(criteriaBuilder.like(lowerAuthor, "%clean%")).thenReturn(authorLike);
        when(criteriaBuilder.like(lowerIsbn, "%clean%")).thenReturn(isbnLike);
        when(criteriaBuilder.or(titleLike, authorLike, isbnLike)).thenReturn(orPredicate);

        Predicate predicate = BookSpecifications.search("  Clean  ")
                .toPredicate(root, query, criteriaBuilder);

        assertThat(predicate).isSameAs(orPredicate);
    }

    @Test
    void shouldBuildStatusPredicateWhenStatusIsProvided() {
        @SuppressWarnings("unchecked")
        Path<Object> statusPath = mock(Path.class);
        Predicate statusPredicate = mock(Predicate.class);

        when(root.get("status")).thenReturn(statusPath);
        when(criteriaBuilder.equal(statusPath, BookStatus.AVAILABLE))
                .thenReturn(statusPredicate);

        Predicate predicate = BookSpecifications.hasStatus(BookStatus.AVAILABLE)
                .toPredicate(root, query, criteriaBuilder);

        assertThat(predicate).isSameAs(statusPredicate);
    }
}
