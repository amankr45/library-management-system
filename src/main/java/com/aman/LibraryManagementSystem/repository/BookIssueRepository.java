package com.aman.LibraryManagementSystem.repository;

import com.aman.LibraryManagementSystem.entity.BookIssue;
import com.aman.LibraryManagementSystem.enums.IssueStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface BookIssueRepository extends JpaRepository<BookIssue,Long> {

    List<BookIssue> findByBookIdOrderByIssueDateDesc(Long bookId);

    List<BookIssue> findByMemberIdOrderByIssueDateDesc(Long memberId);

    List<BookIssue> findByBookCopyIsNull();

    List<BookIssue> findByBookCopyIdOrderByIssueDateDesc(Long bookCopyId);
}
