package com.aman.LibraryManagementSystem.repository;

import com.aman.LibraryManagementSystem.entity.Fine;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface FineRepository extends JpaRepository<Fine, Long>, JpaSpecificationExecutor<Fine> {

    Optional<Fine> findByBookIssueId(Long bookIssueId);

    boolean existsByBookIssueId(Long bookIssueId);

    List<Fine> findByBookIssueIdIn(Collection<Long> bookIssueIds);
}
