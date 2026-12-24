package com.aman.LibraryManagementSystem.service;

import com.aman.LibraryManagementSystem.dto.request.MemberRequest;
import com.aman.LibraryManagementSystem.dto.response.MemberResponse;
import com.aman.LibraryManagementSystem.enums.MemberStatus;
import java.util.List;

public interface MemberService {
    MemberResponse createMember(MemberRequest request);

    MemberResponse getMemberById(Long id);

    List<MemberResponse> getAllMembers();

    MemberResponse updateMember(Long id, MemberRequest request);

    MemberResponse updateMemberStatus(Long id, MemberStatus status);

    void deleteMember(Long id);
}
