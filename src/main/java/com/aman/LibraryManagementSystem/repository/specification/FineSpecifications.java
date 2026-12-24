package com.aman.LibraryManagementSystem.repository.specification;

import com.aman.LibraryManagementSystem.entity.Fine;
import com.aman.LibraryManagementSystem.enums.FineStatus;
import org.springframework.data.jpa.domain.Specification;

public final class FineSpecifications {

    private FineSpecifications() {
    }

    public static Specification<Fine> hasMemberId(Long memberId) {
        if (memberId == null) {
            return Specification.unrestricted();
        }

        return (root, query, criteriaBuilder) ->
                criteriaBuilder.equal(root.get("member").get("id"), memberId);
    }

    public static Specification<Fine> hasStatus(FineStatus status) {
        if (status == null) {
            return Specification.unrestricted();
        }

        return (root, query, criteriaBuilder) ->
                criteriaBuilder.equal(root.get("status"), status);
    }
}
