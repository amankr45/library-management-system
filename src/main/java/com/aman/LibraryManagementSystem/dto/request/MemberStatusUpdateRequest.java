package com.aman.LibraryManagementSystem.dto.request;

import com.aman.LibraryManagementSystem.enums.MemberStatus;
import jakarta.validation.constraints.NotNull;

public class MemberStatusUpdateRequest {

    @NotNull(message = "Member status is required.")
    private MemberStatus status;

    public MemberStatusUpdateRequest() {
    }

    public MemberStatusUpdateRequest(MemberStatus status) {
        this.status = status;
    }

    public MemberStatus getStatus() {
        return status;
    }

    public void setStatus(MemberStatus status) {
        this.status = status;
    }
}
