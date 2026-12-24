package com.aman.LibraryManagementSystem.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.aman.LibraryManagementSystem.TestcontainersConfiguration;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class MemberRepositoryTest {

    @Autowired private MemberRepository memberRepository;

    // ============================================================
    // SAVE
    // ============================================================

    @Test
    void shouldSaveMemberSuccessfully() {

        Member member =
                new Member(
                        "Test Member",
                        "test-member-001@test.com",
                        "9876543210",
                        MembershipType.STUDENT);

        Member savedMember = memberRepository.save(member);

        assertThat(savedMember.getId()).isNotNull();

        assertThat(savedMember.getName()).isEqualTo("Test Member");

        assertThat(savedMember.getEmail()).isEqualTo("test-member-001@test.com");

        assertThat(savedMember.getPhone()).isEqualTo("9876543210");

        assertThat(savedMember.getMembershipType()).isEqualTo(MembershipType.STUDENT);
    }

    // ============================================================
    // FIND BY ID
    // ============================================================

    @Test
    void shouldFindMemberByIdSuccessfully() {

        Member member =
                memberRepository.save(
                        new Member(
                                "Find Member",
                                "find-member-001@test.com",
                                "9876543211",
                                MembershipType.STUDENT));

        Optional<Member> result = memberRepository.findById(member.getId());

        assertThat(result).isPresent();

        assertThat(result.get().getId()).isEqualTo(member.getId());

        assertThat(result.get().getName()).isEqualTo("Find Member");
    }

    // ============================================================
    // EXISTS BY EMAIL
    // ============================================================

    @Test
    void shouldReturnTrueWhenEmailExists() {

        memberRepository.save(
                new Member(
                        "Exists Member",
                        "exists-member-001@test.com",
                        "9876543221",
                        MembershipType.STUDENT));

        boolean exists = memberRepository.existsByEmail("exists-member-001@test.com");

        assertThat(exists).isTrue();
    }

    // ============================================================
    // EMAIL DOES NOT EXIST
    // ============================================================

    @Test
    void shouldReturnFalseWhenEmailDoesNotExist() {

        boolean exists = memberRepository.existsByEmail("does-not-exist@test.com");

        assertThat(exists).isFalse();
    }

    // ============================================================
    // KEYSET CURSOR PAGINATION
    // ============================================================

    @Test
    void shouldTraverseMembersInAscendingIdOrderWithoutDuplicatesOrSkips() {
        Member m1 =
                memberRepository.save(
                        new Member(
                                "M1", "keyset-m1@test.com", "9000000001", MembershipType.STUDENT));
        Member m2 =
                memberRepository.save(
                        new Member(
                                "M2", "keyset-m2@test.com", "9000000002", MembershipType.STUDENT));
        Member m3 =
                memberRepository.save(
                        new Member(
                                "M3", "keyset-m3@test.com", "9000000003", MembershipType.FACULTY));
        Member m4 =
                memberRepository.save(
                        new Member("M4", "keyset-m4@test.com", "9000000004", MembershipType.STAFF));
        Member m5 =
                memberRepository.save(
                        new Member(
                                "M5", "keyset-m5@test.com", "9000000005", MembershipType.STUDENT));

        List<Long> traversedIds = new ArrayList<>();
        int pageSize = 2;
        List<Member> batch = memberRepository.findFirstPage(PageRequest.of(0, pageSize + 1));

        while (!batch.isEmpty()) {
            boolean hasNext = batch.size() > pageSize;
            List<Member> slice = hasNext ? batch.subList(0, pageSize) : batch;
            slice.forEach(item -> traversedIds.add(item.getId()));
            if (!hasNext) {
                break;
            }
            Long lastId = slice.get(slice.size() - 1).getId();
            batch = memberRepository.findNextPage(lastId, PageRequest.of(0, pageSize + 1));
        }

        assertThat(traversedIds)
                .containsExactly(m1.getId(), m2.getId(), m3.getId(), m4.getId(), m5.getId());
    }
}
