package com.aman.LibraryManagementSystem.repository;

import com.aman.LibraryManagementSystem.entity.BookIssue;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface BookIssueRepository extends JpaRepository<BookIssue,Long> {

    Page<BookIssue> findByBookIdOrderByIssueDateDesc(Long bookId, Pageable pageable);

    Page<BookIssue> findByMemberIdOrderByIssueDateDesc(Long memberId, Pageable pageable);
}
