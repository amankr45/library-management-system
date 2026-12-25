package com.aman.LibraryManagementSystem.service;

import com.aman.LibraryManagementSystem.dto.response.FineResponse;
import com.aman.LibraryManagementSystem.dto.response.PageResponse;
import com.aman.LibraryManagementSystem.enums.FineStatus;
import org.springframework.data.domain.Pageable;

public interface FineService {

    PageResponse<FineResponse> getFines(Long memberId, FineStatus status, Pageable pageable);

    FineResponse getFineById(Long fineId);

    FineResponse payFine(Long fineId);

    FineResponse waiveFine(Long fineId, String reason);
}
