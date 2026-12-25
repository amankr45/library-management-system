package com.aman.LibraryManagementSystem.repository;

import com.aman.LibraryManagementSystem.entity.Fine;
import com.aman.LibraryManagementSystem.enums.FineStatus;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface FineRepository extends JpaRepository<Fine, Long>, JpaSpecificationExecutor<Fine> {

    Optional<Fine> findByBookIssueId(Long bookIssueId);

    boolean existsByBookIssueId(Long bookIssueId);

    List<Fine> findByBookIssueIdIn(Collection<Long> bookIssueIds);

    @Query(
            """
            SELECT COALESCE(SUM(f.amount - f.amountPaid), 0)
            FROM Fine f
            WHERE f.member.id = :memberId
              AND f.status = com.aman.LibraryManagementSystem.enums.FineStatus.UNPAID
            """)
    BigDecimal sumUnpaidAmountByMemberId(@Param("memberId") Long memberId);

    long countByMemberIdAndStatus(Long memberId, FineStatus status);
}
