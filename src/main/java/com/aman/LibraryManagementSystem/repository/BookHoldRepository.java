package com.aman.LibraryManagementSystem.repository;

import com.aman.LibraryManagementSystem.entity.BookHold;
import com.aman.LibraryManagementSystem.enums.HoldStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface BookHoldRepository extends JpaRepository<BookHold, Long> {

    boolean existsByBookId(Long bookId);

    boolean existsByBookIdAndMemberIdAndStatusIn(
            Long bookId, Long memberId, Collection<HoldStatus> statuses);

    boolean existsByBookIdAndMemberIdNotAndStatusIn(
            Long bookId, Long memberId, Collection<HoldStatus> statuses);

    boolean existsByBookCopyIdAndStatus(Long bookCopyId, HoldStatus status);

    long countByMemberIdAndStatusIn(Long memberId, Collection<HoldStatus> statuses);

    @Query(
            """
            SELECT COUNT(h) FROM BookHold h
            WHERE h.book.id = :bookId
              AND h.status = :status
              AND h.id <> :holdId
              AND (h.placedAt < :placedAt OR (h.placedAt = :placedAt AND h.id < :holdId))
            """)
    long countQueuedAhead(
            @Param("bookId") Long bookId,
            @Param("status") HoldStatus status,
            @Param("placedAt") Instant placedAt,
            @Param("holdId") Long holdId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT h FROM BookHold h WHERE h.id = :holdId")
    Optional<BookHold> findByIdForUpdate(@Param("holdId") Long holdId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
            SELECT h FROM BookHold h
            WHERE h.book.id = :bookId
              AND h.status = :status
            ORDER BY h.placedAt ASC, h.id ASC
            """)
    List<BookHold> findByBookIdAndStatusOrderByPlacedAtAscIdAscForUpdate(
            @Param("bookId") Long bookId, @Param("status") HoldStatus status, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
            SELECT h FROM BookHold h
            WHERE h.book.id = :bookId
              AND h.member.id = :memberId
              AND h.status = :status
            ORDER BY h.placedAt ASC, h.id ASC
            """)
    List<BookHold> findByBookIdAndMemberIdAndStatusForUpdate(
            @Param("bookId") Long bookId,
            @Param("memberId") Long memberId,
            @Param("status") HoldStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
            SELECT h FROM BookHold h
            WHERE h.bookCopy.id = :bookCopyId
              AND h.member.id = :memberId
              AND h.status = :status
            """)
    Optional<BookHold> findByBookCopyIdAndMemberIdAndStatusForUpdate(
            @Param("bookCopyId") Long bookCopyId,
            @Param("memberId") Long memberId,
            @Param("status") HoldStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
            SELECT h FROM BookHold h
            WHERE h.status = :status
              AND h.pickupExpiresAt IS NOT NULL
              AND h.pickupExpiresAt < :now
            ORDER BY h.pickupExpiresAt ASC, h.id ASC
            """)
    List<BookHold> findExpiredReadyHoldsForUpdate(
            @Param("status") HoldStatus status, @Param("now") Instant now);

    @Query(
            """
            SELECT h FROM BookHold h
            WHERE (:bookId IS NULL OR h.book.id = :bookId)
              AND (:memberId IS NULL OR h.member.id = :memberId)
              AND (:status IS NULL OR h.status = :status)
            ORDER BY h.placedAt ASC, h.id ASC
            """)
    List<BookHold> findFiltered(
            @Param("bookId") Long bookId,
            @Param("memberId") Long memberId,
            @Param("status") HoldStatus status);
}
