package com.aman.LibraryManagementSystem.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.aman.LibraryManagementSystem.TestcontainersConfiguration;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.MemberStatus;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.repository.specification.MemberSpecifications;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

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

    // ============================================================
    // SPECIFICATION SEARCH & FILTERING
    // ============================================================

    @Test
    void shouldSearchMembersCaseInsensitivelyByNameEmailAndPhone() {
        Member alice =
                memberRepository.save(
                        new Member(
                                "Alice Johnson",
                                "alice.johnson@university.edu",
                                "+14155550101",
                                MembershipType.STUDENT));
        Member bob =
                memberRepository.save(
                        new Member(
                                "Bob Smith",
                                "bob.smith@library.org",
                                "+14155550202",
                                MembershipType.FACULTY));
        Member carol =
                memberRepository.save(
                        new Member(
                                "Carol Davis",
                                "carol.davis@campus.edu",
                                "+14155559999",
                                MembershipType.STAFF));

        Page<Member> byName =
                memberRepository.findAll(
                        MemberSpecifications.matchesSearch("  aLiCe  "), PageRequest.of(0, 20));
        assertThat(byName.getContent()).extracting(Member::getId).containsExactly(alice.getId());

        Page<Member> byEmail =
                memberRepository.findAll(
                        MemberSpecifications.matchesSearch("LIBRARY.ORG"), PageRequest.of(0, 20));
        assertThat(byEmail.getContent()).extracting(Member::getId).containsExactly(bob.getId());

        Page<Member> byPhone =
                memberRepository.findAll(
                        MemberSpecifications.matchesSearch("5559999"), PageRequest.of(0, 20));
        assertThat(byPhone.getContent()).extracting(Member::getId).containsExactly(carol.getId());
    }

    @Test
    void shouldFilterMembersByStatusAndMembershipTypeAndCombinedFilters() {
        Member activeStudent =
                memberRepository.save(
                        new Member(
                                "Priya Sharma",
                                "priya.student@test.com",
                                "9100000001",
                                MembershipType.STUDENT));

        Member suspendedStudent =
                new Member(
                        "Priya Verma",
                        "priya.suspended@test.com",
                        "9100000002",
                        MembershipType.STUDENT);
        suspendedStudent.setStatus(MemberStatus.SUSPENDED);
        suspendedStudent = memberRepository.save(suspendedStudent);

        Member activeFaculty =
                memberRepository.save(
                        new Member(
                                "Priya Nair",
                                "priya.faculty@test.com",
                                "9100000003",
                                MembershipType.FACULTY));

        Page<Member> suspendedOnly =
                memberRepository.findAll(
                        MemberSpecifications.hasStatus(MemberStatus.SUSPENDED),
                        PageRequest.of(0, 20));
        assertThat(suspendedOnly.getContent())
                .extracting(Member::getId)
                .containsExactly(suspendedStudent.getId());

        Page<Member> facultyOnly =
                memberRepository.findAll(
                        MemberSpecifications.hasMembershipType(MembershipType.FACULTY),
                        PageRequest.of(0, 20));
        assertThat(facultyOnly.getContent())
                .extracting(Member::getId)
                .containsExactly(activeFaculty.getId());

        Specification<Member> combined =
                Specification.allOf(
                        MemberSpecifications.matchesSearch("priya"),
                        MemberSpecifications.hasStatus(MemberStatus.ACTIVE),
                        MemberSpecifications.hasMembershipType(MembershipType.STUDENT));
        Page<Member> combinedResult =
                memberRepository.findAll(combined, PageRequest.of(0, 20, Sort.by("id")));
        assertThat(combinedResult.getContent())
                .extracting(Member::getId)
                .containsExactly(activeStudent.getId());
    }

    @Test
    void shouldTreatNullAndBlankSearchAsUnrestricted() {
        Member m1 =
                memberRepository.save(
                        new Member(
                                "Member One", "m1@test.com", "9200000001", MembershipType.STAFF));
        Member m2 =
                memberRepository.save(
                        new Member(
                                "Member Two", "m2@test.com", "9200000002", MembershipType.STUDENT));

        Specification<Member> blankSpec =
                Specification.allOf(
                        MemberSpecifications.matchesSearch("   "),
                        MemberSpecifications.hasStatus(null),
                        MemberSpecifications.hasMembershipType(null));

        Page<Member> blankResult =
                memberRepository.findAll(blankSpec, PageRequest.of(0, 20, Sort.by("id")));
        assertThat(blankResult.getContent())
                .extracting(Member::getId)
                .containsExactly(m1.getId(), m2.getId());

        Page<Member> nullResult =
                memberRepository.findAll(
                        MemberSpecifications.matchesSearch(null),
                        PageRequest.of(0, 20, Sort.by("id")));
        assertThat(nullResult.getContent())
                .extracting(Member::getId)
                .containsExactly(m1.getId(), m2.getId());
    }

    @Test
    void shouldEscapeSqlLikeWildcardsInSearchQuery() {
        Member percentMember =
                memberRepository.save(
                        new Member(
                                "100% Scholar",
                                "percent@test.com", "9300000001", MembershipType.STUDENT));
        Member underscoreMember =
                memberRepository.save(
                        new Member(
                                "Normal User",
                                "alice_smith@test.com",
                                "9300000002",
                                MembershipType.STUDENT));
        Member backslashMember =
                memberRepository.save(
                        new Member(
                                "Path\\User",
                                "backslash@test.com",
                                "9300000003",
                                MembershipType.STUDENT));
        memberRepository.save(
                new Member(
                        "Plain Member",
                        "alice-smith@test.com",
                        "9300000004",
                        MembershipType.STUDENT));

        Page<Member> percentResult =
                memberRepository.findAll(
                        MemberSpecifications.matchesSearch("%"), PageRequest.of(0, 20));
        assertThat(percentResult.getContent())
                .extracting(Member::getId)
                .containsExactly(percentMember.getId());

        Page<Member> underscoreResult =
                memberRepository.findAll(
                        MemberSpecifications.matchesSearch("_"), PageRequest.of(0, 20));
        assertThat(underscoreResult.getContent())
                .extracting(Member::getId)
                .containsExactly(underscoreMember.getId());

        Page<Member> backslashResult =
                memberRepository.findAll(
                        MemberSpecifications.matchesSearch("\\"), PageRequest.of(0, 20));
        assertThat(backslashResult.getContent())
                .extracting(Member::getId)
                .containsExactly(backslashMember.getId());
    }
}
