package com.aman.LibraryManagementSystem.service;

import com.aman.LibraryManagementSystem.dto.request.MemberRequest;
import com.aman.LibraryManagementSystem.dto.response.CursorPageResponse;
import com.aman.LibraryManagementSystem.dto.response.MemberBalanceResponse;
import com.aman.LibraryManagementSystem.dto.response.MemberResponse;
import com.aman.LibraryManagementSystem.dto.response.PageResponse;
import com.aman.LibraryManagementSystem.enums.MemberStatus;
import org.springframework.data.domain.Pageable;

public interface MemberService {
    MemberResponse createMember(MemberRequest request);

    MemberResponse getMemberById(Long id);

    MemberBalanceResponse getMemberBalance(Long id);

    PageResponse<MemberResponse> getAllMembers(Pageable pageable);

    CursorPageResponse<MemberResponse> getAllMembers(String cursor, Integer limit);

    MemberResponse updateMember(Long id, MemberRequest request);

    MemberResponse updateMemberStatus(Long id, MemberStatus status);

    void deleteMember(Long id);
}
