package com.aman.LibraryManagementSystem.service;

import com.aman.LibraryManagementSystem.dto.request.MemberRequest;
import com.aman.LibraryManagementSystem.dto.response.CursorPageResponse;
import com.aman.LibraryManagementSystem.dto.response.MemberResponse;

public interface MemberService {
    MemberResponse createMember(MemberRequest request);
    MemberResponse getMemberById(Long id);
    CursorPageResponse<MemberResponse> getAllMembers(String cursor, Integer limit);
    MemberResponse updateMember(Long id, MemberRequest request);
    void deleteMember(Long id);

}
