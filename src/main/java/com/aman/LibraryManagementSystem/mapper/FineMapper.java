package com.aman.LibraryManagementSystem.mapper;

import com.aman.LibraryManagementSystem.dto.response.FineResponse;
import com.aman.LibraryManagementSystem.entity.Fine;
import org.springframework.stereotype.Component;

@Component
public class FineMapper {

    public FineResponse toResponse(Fine fine) {
        return new FineResponse(
                fine.getId(),
                fine.getBookIssue().getId(),
                fine.getMember().getId(),
                fine.getOverdueDays(),
                fine.getAmount(),
                fine.getAmountPaid(),
                fine.getRemainingAmount(),
                fine.getStatus(),
                fine.getAssessedDate(),
                fine.getSettledDate(),
                fine.getWaiverReason());
    }
}
