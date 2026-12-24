package com.aman.LibraryManagementSystem.service;

import com.aman.LibraryManagementSystem.exception.ResourceInUseException;
import com.aman.LibraryManagementSystem.exception.member.MemberNotFoundException;
import com.aman.LibraryManagementSystem.mapper.MemberMapper;
import com.aman.LibraryManagementSystem.repository.BookIssueRepository;
import com.aman.LibraryManagementSystem.repository.MemberRepository;
import com.aman.LibraryManagementSystem.service.impl.MemberServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertThrows;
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
