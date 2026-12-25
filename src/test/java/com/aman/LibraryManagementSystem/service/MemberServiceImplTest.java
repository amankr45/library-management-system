package com.aman.LibraryManagementSystem.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.aman.LibraryManagementSystem.dto.response.CursorPageResponse;
import com.aman.LibraryManagementSystem.dto.response.MemberResponse;
import com.aman.LibraryManagementSystem.dto.response.PageResponse;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.MemberStatus;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.exception.ResourceInUseException;
import com.aman.LibraryManagementSystem.exception.member.MemberNotFoundException;
import com.aman.LibraryManagementSystem.exception.pagination.InvalidCursorException;
import com.aman.LibraryManagementSystem.exception.pagination.InvalidPaginationParameterException;
import com.aman.LibraryManagementSystem.mapper.MemberMapper;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.MemberRepository;
import com.aman.LibraryManagementSystem.service.impl.MemberServiceImpl;
import com.aman.LibraryManagementSystem.util.CursorCodec;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

@ExtendWith(MockitoExtension.class)
class MemberServiceImplTest {

    @Mock private MemberRepository memberRepository;

    @Mock private BookIssueRepository bookIssueRepository;

    @Mock private MemberMapper memberMapper;

    @InjectMocks private MemberServiceImpl memberService;

    @Test
    void shouldGetAllMembersPaginatedSuccessfully() {
        Pageable pageable = PageRequest.of(0, 20);
        Member member1 = mock(Member.class);
        Member member2 = mock(Member.class);
        MemberResponse response1 = mock(MemberResponse.class);
        MemberResponse response2 = mock(MemberResponse.class);

        Page<Member> page = new PageImpl<>(List.of(member1, member2), pageable, 25);

        when(memberRepository.findAll(any(Specification.class), eq(pageable))).thenReturn(page);
        when(memberMapper.toResponse(member1)).thenReturn(response1);
        when(memberMapper.toResponse(member2)).thenReturn(response2);

        PageResponse<MemberResponse> result = memberService.getAllMembers(pageable);

        assertEquals(2, result.getContent().size());
        assertSame(response1, result.getContent().getFirst());
        assertSame(response2, result.getContent().get(1));
        assertEquals(0, result.getPage());
        assertEquals(20, result.getSize());
        assertEquals(25, result.getTotalElements());
        assertEquals(2, result.getTotalPages());
        assertTrue(result.isFirst());
        assertFalse(result.isLast());

        verify(memberRepository).findAll(any(Specification.class), eq(pageable));
        verify(memberMapper).toResponse(member1);
        verify(memberMapper).toResponse(member2);
    }

    @Test
    void shouldGetAllMembersFilteredBySearchStatusAndMembershipTypeSuccessfully() {
        Pageable pageable = PageRequest.of(0, 10);
        Member member = mock(Member.class);
        MemberResponse response = mock(MemberResponse.class);
        Page<Member> page = new PageImpl<>(List.of(member), pageable, 1);

        when(memberRepository.findAll(any(Specification.class), eq(pageable))).thenReturn(page);
        when(memberMapper.toResponse(member)).thenReturn(response);

        PageResponse<MemberResponse> result =
                memberService.getAllMembers(
                        "alice", MemberStatus.ACTIVE, MembershipType.STUDENT, pageable);

        assertEquals(1, result.getContent().size());
        assertSame(response, result.getContent().getFirst());
        assertEquals(0, result.getPage());
        assertEquals(10, result.getSize());
        assertEquals(1, result.getTotalElements());
        assertEquals(1, result.getTotalPages());
        assertTrue(result.isFirst());
        assertTrue(result.isLast());

        verify(memberRepository).findAll(any(Specification.class), eq(pageable));
        verify(memberMapper).toResponse(member);
    }

    @Test
    void shouldReturnEmptyPageWhenNoMembersExist() {
        Pageable pageable = PageRequest.of(0, 20);
        when(memberRepository.findAll(any(Specification.class), eq(pageable)))
                .thenReturn(Page.empty(pageable));

        PageResponse<MemberResponse> result = memberService.getAllMembers(pageable);

        assertNotNull(result);
        assertTrue(result.getContent().isEmpty());
        assertEquals(0, result.getTotalElements());
        assertEquals(0, result.getTotalPages());
        assertTrue(result.isFirst());
        assertTrue(result.isLast());

        verify(memberRepository).findAll(any(Specification.class), eq(pageable));
        verifyNoInteractions(memberMapper);
    }

    @Test
    void shouldGetAllMembersByCursorPaginationSuccessfully() {
        Member member1 = mock(Member.class);
        Member member2 = mock(Member.class);
        Member member3 = mock(Member.class);
        when(member2.getId()).thenReturn(2L);
        MemberResponse response1 = mock(MemberResponse.class);
        MemberResponse response2 = mock(MemberResponse.class);

        when(memberRepository.findFirstPage(PageRequest.of(0, 3)))
                .thenReturn(List.of(member1, member2, member3));
        when(memberMapper.toResponse(member1)).thenReturn(response1);
        when(memberMapper.toResponse(member2)).thenReturn(response2);

        CursorPageResponse<MemberResponse> result = memberService.getAllMembers(null, 2);

        assertEquals(2, result.getSize());
        assertTrue(result.isHasNext());
        assertEquals(CursorCodec.encodeMemberCursor(2L), result.getNextCursor());
        assertSame(response1, result.getContent().getFirst());
        assertSame(response2, result.getContent().get(1));
        verify(memberMapper, never()).toResponse(member3);
    }

    @Test
    void shouldRejectInvalidMemberCursorAndLimitWithoutQueryingRepository() {
        assertThrows(InvalidCursorException.class, () -> memberService.getAllMembers("bad!", 10));
        assertThrows(
                InvalidPaginationParameterException.class,
                () -> memberService.getAllMembers(null, 0));

        verifyNoInteractions(memberRepository, memberMapper);
    }

    @Test
    void shouldBlockDeleteWhenMemberHasIssueRecords() {
        Long memberId = 1L;

        when(memberRepository.existsById(memberId)).thenReturn(true);
        when(bookIssueRepository.existsByMemberId(memberId)).thenReturn(true);

        assertThrows(ResourceInUseException.class, () -> memberService.deleteMember(memberId));

        verify(bookIssueRepository).existsByMemberId(memberId);
        verify(memberRepository, never()).deleteById(any());
    }

    @Test
    void shouldDeleteMemberWhenNoIssueRecordsExist() {
        Long memberId = 1L;

        when(memberRepository.existsById(memberId)).thenReturn(true);
        when(bookIssueRepository.existsByMemberId(memberId)).thenReturn(false);

        memberService.deleteMember(memberId);

        verify(bookIssueRepository).existsByMemberId(memberId);
        verify(memberRepository).deleteById(memberId);
    }

    @Test
    void shouldThrowMemberNotFoundWhenDeletingNonExistingMember() {
        Long memberId = 999L;

        when(memberRepository.existsById(memberId)).thenReturn(false);

        assertThrows(MemberNotFoundException.class, () -> memberService.deleteMember(memberId));

        verifyNoInteractions(bookIssueRepository);
        verify(memberRepository, never()).deleteById(any());
    }
}
