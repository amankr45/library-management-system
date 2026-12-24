package com.aman.LibraryManagementSystem.repository;

import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.enums.MemberStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface MemberRepository extends JpaRepository<Member,Long> {

    Optional<Member> findByEmail(String email);

    List<Member> findByNameContainingIgnoreCase(String name);

    List<Member> findByMembershipType(MembershipType membershipType);

    List<Member> findByStatus(MemberStatus memberStatus);

    boolean existsByEmail(String email);

    @Query("""
            SELECT m FROM Member m
            ORDER BY m.id ASC
            """)
    List<Member> findFirstPage(Pageable pageable);

    @Query("""
            SELECT m FROM Member m
            WHERE m.id > :cursorId
            ORDER BY m.id ASC
            """)
    List<Member> findNextPage(
            @Param("cursorId") Long cursorId,
            Pageable pageable
    );
}
