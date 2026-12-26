package com.aman.LibraryManagementSystem.repository;

import com.aman.LibraryManagementSystem.entity.Member;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberRepository extends JpaRepository<Member, Long> {

    boolean existsByEmail(String email);

    Optional<Member> findByEmail(String email);

    Optional<Member> findByEmailIgnoreCase(String email);

    @Query(
            """
            SELECT m FROM Member m
            ORDER BY m.id ASC
            """)
    List<Member> findFirstPage(Pageable pageable);

    @Query(
            """
            SELECT m FROM Member m
            WHERE m.id > :cursorId
            ORDER BY m.id ASC
            """)
    List<Member> findNextPage(@Param("cursorId") Long cursorId, Pageable pageable);
}
