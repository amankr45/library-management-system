package com.aman.LibraryManagementSystem.service;

import com.aman.LibraryManagementSystem.dto.response.CursorPageResponse;
import com.aman.LibraryManagementSystem.dto.response.MemberResponse;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.exception.ResourceInUseException;
import com.aman.LibraryManagementSystem.exception.member.MemberNotFoundException;
import com.aman.LibraryManagementSystem.exception.pagination.InvalidCursorException;
import com.aman.LibraryManagementSystem.exception.pagination.InvalidPaginationParameterException;
import com.aman.LibraryManagementSystem.mapper.MemberMapper;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.MemberRepository;
import com.aman.LibraryManagementSystem.service.impl.MemberServiceImpl;
import com.aman.LibraryManagementSystem.util.CursorCodec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MemberServiceImplTest {

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private BookIssueRepository bookIssueRepository;

    @Mock
    private MemberMapper memberMapper;

    @InjectMocks
    private MemberServiceImpl memberService;

    @Test
    void shouldReturnFirstPageWithNextCursorWhenMoreRowsExist() {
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

        CursorPageResponse<MemberResponse> page = memberService.getAllMembers(null, 2);

        assertEquals(2, page.getSize());
        assertEquals(List.of(response1, response2), page.getContent());
        assertTrue(page.isHasNext());
        assertEquals(CursorCodec.encodeMemberCursor(2L), page.getNextCursor());

        verify(memberRepository).findFirstPage(PageRequest.of(0, 3));
        verify(memberMapper, never()).toResponse(member3);
    }

    @Test
    void shouldReturnNextPageUsingDecodedCursorAndNullNextCursorOnLastSlice() {
        String cursor = CursorCodec.encodeMemberCursor(2L);
        Member member3 = mock(Member.class);
        MemberResponse response3 = mock(MemberResponse.class);

        when(memberRepository.findNextPage(2L, PageRequest.of(0, 3)))
                .thenReturn(List.of(member3));
        when(memberMapper.toResponse(member3)).thenReturn(response3);

        CursorPageResponse<MemberResponse> page = memberService.getAllMembers(cursor, 2);

        assertEquals(1, page.getSize());
        assertEquals(List.of(response3), page.getContent());
        assertFalse(page.isHasNext());
        assertNull(page.getNextCursor());

        verify(memberRepository).findNextPage(2L, PageRequest.of(0, 3));
    }

    @Test
    void shouldUseDefaultLimitAndCapLimitAboveMaximum() {
        when(memberRepository.findFirstPage(PageRequest.of(0, CursorCodec.DEFAULT_LIMIT + 1)))
                .thenReturn(List.of());
        when(memberRepository.findFirstPage(PageRequest.of(0, CursorCodec.MAX_LIMIT + 1)))
                .thenReturn(List.of());

        CursorPageResponse<MemberResponse> defaultPage = memberService.getAllMembers(null, null);
        CursorPageResponse<MemberResponse> cappedPage = memberService.getAllMembers(null, 500);

        assertTrue(defaultPage.getContent().isEmpty());
        assertFalse(defaultPage.isHasNext());
        assertNull(defaultPage.getNextCursor());

        assertTrue(cappedPage.getContent().isEmpty());
        verify(memberRepository).findFirstPage(PageRequest.of(0, CursorCodec.DEFAULT_LIMIT + 1));
        verify(memberRepository).findFirstPage(PageRequest.of(0, CursorCodec.MAX_LIMIT + 1));
    }

    @Test
    void shouldRejectInvalidCursorAndInvalidLimitWithoutQueryingRepository() {
        assertThrows(
                InvalidCursorException.class,
                () -> memberService.getAllMembers("invalid-cursor!", 10)
        );
        assertThrows(
                InvalidPaginationParameterException.class,
                () -> memberService.getAllMembers(null, 0)
        );

        verifyNoInteractions(memberRepository, memberMapper);
    }

    @Test
    void shouldBlockDeleteWhenMemberHasIssueRecords() {
        Long memberId = 1L;

        when(memberRepository.existsById(memberId)).thenReturn(true);
        when(bookIssueRepository.existsByMemberId(memberId)).thenReturn(true);

        assertThrows(
                ResourceInUseException.class,
                () -> memberService.deleteMember(memberId)
        );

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

        assertThrows(
                MemberNotFoundException.class,
                () -> memberService.deleteMember(memberId)
        );

        verifyNoInteractions(bookIssueRepository);
        verify(memberRepository, never()).deleteById(any());
    }
}
