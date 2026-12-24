package com.aman.LibraryManagementSystem.repository;

import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class MemberRepositoryTest {

    @Autowired
    private MemberRepository memberRepository;

    // ============================================================
    // SAVE
    // ============================================================

    @Test
    void shouldSaveMemberSuccessfully() {

        Member member = new Member(
                "Test Member",
                "test-member-001@test.com",
                "9876543210",
                MembershipType.STUDENT
        );

        Member savedMember =
                memberRepository.save(member);

        assertThat(savedMember.getId())
                .isNotNull();

        assertThat(savedMember.getName())
                .isEqualTo("Test Member");

        assertThat(savedMember.getEmail())
                .isEqualTo("test-member-001@test.com");

        assertThat(savedMember.getPhone())
                .isEqualTo("9876543210");

        assertThat(savedMember.getMembershipType())
                .isEqualTo(MembershipType.STUDENT);
    }

    // ============================================================
    // FIND BY ID
    // ============================================================

    @Test
    void shouldFindMemberByIdSuccessfully() {

        Member member = memberRepository.save(
                new Member(
                        "Find Member",
                        "find-member-001@test.com",
                        "9876543211",
                        MembershipType.STUDENT
                )
        );

        Optional<Member> result =
                memberRepository.findById(member.getId());

        assertThat(result)
                .isPresent();

        assertThat(result.get().getId())
                .isEqualTo(member.getId());

        assertThat(result.get().getName())
                .isEqualTo("Find Member");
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
                        MembershipType.STUDENT
                )
        );

        boolean exists =
                memberRepository.existsByEmail(
                        "exists-member-001@test.com"
                );

        assertThat(exists)
                .isTrue();
    }

    // ============================================================
    // EMAIL DOES NOT EXIST
    // ============================================================

    @Test
    void shouldReturnFalseWhenEmailDoesNotExist() {

        boolean exists =
                memberRepository.existsByEmail(
                        "does-not-exist@test.com"
                );

        assertThat(exists)
                .isFalse();
    }
}