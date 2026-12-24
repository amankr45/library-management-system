package com.aman.LibraryManagementSystem.dto.request;

import jakarta.validation.constraints.Size;

public class WaiveFineRequest {

    @Size(max = 500, message = "Waiver reason must not exceed 500 characters")
    private String reason;

    public WaiveFineRequest() {
    }

    public WaiveFineRequest(String reason) {
        this.reason = reason;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
