package com.aman.LibraryManagementSystem.repository.specification;

import com.aman.LibraryManagementSystem.entity.BookIssue;
import com.aman.LibraryManagementSystem.enums.IssueStatus;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;

public final class BookIssueSpecifications {

    private BookIssueSpecifications() {
    }

    public static Specification<BookIssue> hasStatus(IssueStatus status) {
        if (status == null) {
            return Specification.unrestricted();
        }

        return (root, query, criteriaBuilder) ->
                criteriaBuilder.equal(root.get("issueStatus"), status);
    }

    public static Specification<BookIssue> hasMemberId(Long memberId) {
        if (memberId == null) {
            return Specification.unrestricted();
        }

        return (root, query, criteriaBuilder) ->
                criteriaBuilder.equal(root.get("member").get("id"), memberId);
    }

    public static Specification<BookIssue> hasBookId(Long bookId) {
        if (bookId == null) {
            return Specification.unrestricted();
        }

        return (root, query, criteriaBuilder) ->
                criteriaBuilder.equal(root.get("book").get("id"), bookId);
    }

    public static Specification<BookIssue> isOverdueOnly(
            Boolean overdueOnly,
            LocalDate currentDate
    ) {
        if (!Boolean.TRUE.equals(overdueOnly)) {
            return Specification.unrestricted();
        }

        return (root, query, criteriaBuilder) ->
                criteriaBuilder.and(
                        criteriaBuilder.notEqual(
                                root.get("issueStatus"),
                                IssueStatus.RETURNED
                        ),
                        criteriaBuilder.or(
                                criteriaBuilder.equal(
                                        root.get("issueStatus"),
                                        IssueStatus.OVERDUE
                                ),
                                criteriaBuilder.lessThan(
                                        root.get("dueDate"),
                                        currentDate
                                )
                        )
                );
    }
}
