package com.aman.LibraryManagementSystem.repository;

import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import jakarta.persistence.LockModeType;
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
public interface BookCopyRepository extends JpaRepository<BookCopy, Long> {

    List<BookCopy> findByBookIdOrderByIdAsc(Long bookId);

    List<BookCopy> findByBookIdIn(Collection<Long> bookIds);

    Optional<BookCopy> findByIdAndBookId(Long id, Long bookId);

    long countByBookId(Long bookId);

    long countByBookIdAndStatus(Long bookId, BookStatus status);

    boolean existsByBookId(Long bookId);

    boolean existsByBarcode(String barcode);

    @Query("SELECT c.barcode FROM BookCopy c WHERE c.barcode IN :barcodes")
    List<String> findBarcodesByBarcodeIn(@Param("barcodes") Collection<String> barcodes);

    @Query(
            "SELECT c.book.id, COUNT(c) FROM BookCopy c WHERE c.book.id IN :bookIds GROUP BY c.book.id")
    List<Object[]> countCopiesByBookIdIn(@Param("bookIds") Collection<Long> bookIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            "SELECT c FROM BookCopy c WHERE c.book.id = :bookId AND c.status = :status ORDER BY c.id ASC")
    List<BookCopy> findByBookIdAndStatusForUpdate(
            @Param("bookId") Long bookId, @Param("status") BookStatus status, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM BookCopy c WHERE c.id = :copyId AND c.book.id = :bookId")
    Optional<BookCopy> findByIdAndBookIdForUpdate(
            @Param("copyId") Long copyId, @Param("bookId") Long bookId);
}
