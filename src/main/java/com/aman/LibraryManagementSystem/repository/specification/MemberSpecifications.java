package com.aman.LibraryManagementSystem.repository.specification;

import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.MemberStatus;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

public final class MemberSpecifications {

    private static final char LIKE_ESCAPE_CHAR = '\\';

    private MemberSpecifications() {}

    public static Specification<Member> matchesSearch(String search) {
        if (search == null || search.isBlank()) {
            return Specification.unrestricted();
        }

        String normalized = search.trim().toLowerCase(Locale.ROOT);
        String escaped = normalized.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        String pattern = "%" + escaped + "%";

        return (root, query, criteriaBuilder) ->
                criteriaBuilder.or(
                        criteriaBuilder.like(
                                criteriaBuilder.lower(root.get("name")), pattern, LIKE_ESCAPE_CHAR),
                        criteriaBuilder.like(
                                criteriaBuilder.lower(root.get("email")),
                                pattern,
                                LIKE_ESCAPE_CHAR),
                        criteriaBuilder.like(
                                criteriaBuilder.lower(root.get("phone")),
                                pattern,
                                LIKE_ESCAPE_CHAR));
    }

    public static Specification<Member> hasStatus(MemberStatus status) {
        if (status == null) {
            return Specification.unrestricted();
        }

        return (root, query, criteriaBuilder) -> criteriaBuilder.equal(root.get("status"), status);
    }

    public static Specification<Member> hasMembershipType(MembershipType membershipType) {
        if (membershipType == null) {
            return Specification.unrestricted();
        }

        return (root, query, criteriaBuilder) ->
                criteriaBuilder.equal(root.get("membershipType"), membershipType);
    }
}
