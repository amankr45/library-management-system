package com.aman.LibraryManagementSystem.service;

import com.aman.LibraryManagementSystem.dto.response.MemberResponse;
import com.aman.LibraryManagementSystem.entity.Member;
import com.aman.LibraryManagementSystem.enums.MemberStatus;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.exception.member.MemberNotFoundException;
import com.aman.LibraryManagementSystem.mapper.MemberMapper;
import com.aman.LibraryManagementSystem.repository.MemberRepository;
import com.aman.LibraryManagementSystem.service.impl.MemberServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MemberServiceImplTest {

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private MemberMapper memberMapper;

    @InjectMocks
    private MemberServiceImpl memberService;

    @Test
    void shouldUpdateMemberStatusToSuspended() {
        Long memberId = 1L;
        Member member = new Member("Aman Kumar", "aman@test.com", "9876543210", MembershipType.STUDENT);
        MemberResponse expectedResponse = new MemberResponse(
                memberId, "Aman Kumar", "aman@test.com", "9876543210",
                MembershipType.STUDENT, MemberStatus.SUSPENDED
        );

        when(memberRepository.findById(memberId)).thenReturn(Optional.of(member));
        when(memberRepository.save(member)).thenReturn(member);
        when(memberMapper.toResponse(member)).thenReturn(expectedResponse);

        MemberResponse result = memberService.updateMemberStatus(memberId, MemberStatus.SUSPENDED);

        assertEquals(MemberStatus.SUSPENDED, member.getStatus());
        assertSame(expectedResponse, result);
        verify(memberRepository).save(member);
    }

    @Test
    void shouldUpdateMemberStatusToInactiveAndBackToActive() {
        Long memberId = 2L;
        Member member = new Member("Jane Doe", "jane@test.com", "9876543211", MembershipType.FACULTY);
        MemberResponse inactiveResponse = new MemberResponse(
                memberId, "Jane Doe", "jane@test.com", "9876543211",
                MembershipType.FACULTY, MemberStatus.INACTIVE
        );
        MemberResponse activeResponse = new MemberResponse(
                memberId, "Jane Doe", "jane@test.com", "9876543211",
                MembershipType.FACULTY, MemberStatus.ACTIVE
        );

        when(memberRepository.findById(memberId)).thenReturn(Optional.of(member));
        when(memberRepository.save(member)).thenReturn(member);
        when(memberMapper.toResponse(member)).thenReturn(inactiveResponse, activeResponse);

        MemberResponse firstResult = memberService.updateMemberStatus(memberId, MemberStatus.INACTIVE);
        assertEquals(MemberStatus.INACTIVE, member.getStatus());
        assertSame(inactiveResponse, firstResult);

        MemberResponse secondResult = memberService.updateMemberStatus(memberId, MemberStatus.ACTIVE);
        assertEquals(MemberStatus.ACTIVE, member.getStatus());
        assertSame(activeResponse, secondResult);
    }

    @Test
    void shouldThrowMemberNotFoundWhenUpdatingStatusOfNonExistentMember() {
        when(memberRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(
                MemberNotFoundException.class,
                () -> memberService.updateMemberStatus(999L, MemberStatus.SUSPENDED)
        );
        verify(memberRepository, never()).save(any());
    }
}
