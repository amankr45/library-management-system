package com.aman.LibraryManagementSystem.repository;

import com.aman.LibraryManagementSystem.entity.BookIssue;
import com.aman.LibraryManagementSystem.enums.IssueStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
@Repository
public interface BookIssueRepository extends JpaRepository<BookIssue, Long>, JpaSpecificationExecutor<BookIssue> {

    Page<BookIssue> findByBookIdOrderByIssueDateDesc(Long bookId, Pageable pageable);

    Page<BookIssue> findByMemberIdOrderByIssueDateDesc(Long memberId, Pageable pageable);

    List<BookIssue> findByMemberIdOrderByIssueDateDesc(Long memberId);

    long countByMemberIdAndIssueStatusIn(Long memberId, Collection<IssueStatus> statuses);

    List<BookIssue> findByBookCopyIsNull();

    List<BookIssue> findByBookCopyIdOrderByIssueDateDesc(Long bookCopyId);

    boolean existsByBookId(Long bookId);

    boolean existsByMemberId(Long memberId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE BookIssue bi
            SET bi.issueStatus = :overdueStatus
            WHERE bi.issueStatus = :issuedStatus
              AND bi.dueDate < :currentDate
            """)
    int markOverdueIssues(
            @Param("issuedStatus") IssueStatus issuedStatus,
            @Param("overdueStatus") IssueStatus overdueStatus,
            @Param("currentDate") LocalDate currentDate
    );

    Page<BookIssue> findByReturnDateIsNullAndDueDateBefore(
            LocalDate today,
            Pageable pageable
    );

    List<BookIssue> findByReturnDateIsNullAndDueDateBeforeOrderByDueDateAsc(
            LocalDate today
    );

    List<BookIssue> findByIssueStatusAndReturnDateIsNullAndDueDateGreaterThanEqual(
            IssueStatus issueStatus,
            LocalDate today
    );

    List<BookIssue> findByIssueStatus(IssueStatus issueStatus);
}
