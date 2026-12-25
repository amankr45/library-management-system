package com.aman.LibraryManagementSystem.repository;

import com.aman.LibraryManagementSystem.entity.BookIssue;
import com.aman.LibraryManagementSystem.enums.IssueStatus;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface BookIssueRepository
        extends JpaRepository<BookIssue, Long>, JpaSpecificationExecutor<BookIssue> {

    @Override
    @EntityGraph(attributePaths = "bookCopy")
    Page<BookIssue> findAll(Pageable pageable);

    @Override
    @EntityGraph(attributePaths = "bookCopy")
    Page<BookIssue> findAll(Specification<BookIssue> spec, Pageable pageable);

    @EntityGraph(attributePaths = "bookCopy")
    Page<BookIssue> findByBookIdOrderByIssueDateDesc(Long bookId, Pageable pageable);

    @EntityGraph(attributePaths = "bookCopy")
    Page<BookIssue> findByMemberIdOrderByIssueDateDesc(Long memberId, Pageable pageable);

    List<BookIssue> findByMemberIdOrderByIssueDateDesc(Long memberId);

    long countByMemberIdAndIssueStatusIn(Long memberId, Collection<IssueStatus> statuses);

    List<BookIssue> findByBookCopyIsNull();

    List<BookIssue> findByBookCopyIdOrderByIssueDateDesc(Long bookCopyId);

    boolean existsByBookId(Long bookId);

    boolean existsByMemberId(Long memberId);

    @Query(
            """
            SELECT bi FROM BookIssue bi
            LEFT JOIN FETCH bi.bookCopy
            ORDER BY bi.issueDate DESC, bi.id DESC
            """)
    List<BookIssue> findFirstPage(Pageable pageable);

    @Query(
            """
            SELECT bi FROM BookIssue bi
            LEFT JOIN FETCH bi.bookCopy
            WHERE (bi.issueDate, bi.id) < (:cursorDate, :cursorId)
            ORDER BY bi.issueDate DESC, bi.id DESC
            """)
    List<BookIssue> findNextPage(
            @Param("cursorDate") LocalDate cursorDate,
            @Param("cursorId") Long cursorId,
            Pageable pageable);

    @Query(
            """
            SELECT bi FROM BookIssue bi
            LEFT JOIN FETCH bi.bookCopy
            WHERE bi.member.id = :memberId
            ORDER BY bi.issueDate DESC, bi.id DESC
            """)
    List<BookIssue> findMemberHistoryFirstPage(@Param("memberId") Long memberId, Pageable pageable);

    @Query(
            """
            SELECT bi FROM BookIssue bi
            LEFT JOIN FETCH bi.bookCopy
            WHERE bi.member.id = :memberId
              AND (bi.issueDate, bi.id) < (:cursorDate, :cursorId)
            ORDER BY bi.issueDate DESC, bi.id DESC
            """)
    List<BookIssue> findMemberHistoryNextPage(
            @Param("memberId") Long memberId,
            @Param("cursorDate") LocalDate cursorDate,
            @Param("cursorId") Long cursorId,
            Pageable pageable);

    @Query(
            """
            SELECT bi FROM BookIssue bi
            LEFT JOIN FETCH bi.bookCopy
            WHERE bi.book.id = :bookId
            ORDER BY bi.issueDate DESC, bi.id DESC
            """)
    List<BookIssue> findBookHistoryFirstPage(@Param("bookId") Long bookId, Pageable pageable);

    @Query(
            """
            SELECT bi FROM BookIssue bi
            LEFT JOIN FETCH bi.bookCopy
            WHERE bi.book.id = :bookId
              AND (bi.issueDate, bi.id) < (:cursorDate, :cursorId)
            ORDER BY bi.issueDate DESC, bi.id DESC
            """)
    List<BookIssue> findBookHistoryNextPage(
            @Param("bookId") Long bookId,
            @Param("cursorDate") LocalDate cursorDate,
            @Param("cursorId") Long cursorId,
            Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            """
            UPDATE BookIssue bi
            SET bi.issueStatus = :overdueStatus
            WHERE bi.issueStatus = :issuedStatus
              AND bi.dueDate < :currentDate
            """)
    int markOverdueIssues(
            @Param("issuedStatus") IssueStatus issuedStatus,
            @Param("overdueStatus") IssueStatus overdueStatus,
            @Param("currentDate") LocalDate currentDate);

    @EntityGraph(attributePaths = "bookCopy")
    Page<BookIssue> findByReturnDateIsNullAndDueDateBefore(LocalDate today, Pageable pageable);

    List<BookIssue> findByReturnDateIsNullAndDueDateBeforeOrderByDueDateAsc(LocalDate today);

    List<BookIssue> findByIssueStatusAndReturnDateIsNullAndDueDateGreaterThanEqual(
            IssueStatus issueStatus, LocalDate today);

    List<BookIssue> findByIssueStatus(IssueStatus issueStatus);
}
