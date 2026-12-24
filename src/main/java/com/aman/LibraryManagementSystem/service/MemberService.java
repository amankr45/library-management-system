package com.aman.LibraryManagementSystem.service;

import com.aman.LibraryManagementSystem.dto.request.MemberRequest;
import com.aman.LibraryManagementSystem.dto.response.MemberResponse;
import com.aman.LibraryManagementSystem.dto.response.PageResponse;
import org.springframework.data.domain.Pageable;

public interface MemberService {
    MemberResponse createMember(MemberRequest request);
    MemberResponse getMemberById(Long id);
    PageResponse<MemberResponse> getAllMembers(Pageable pageable);
    MemberResponse updateMember(Long id, MemberRequest request);
    void deleteMember(Long id);

}
