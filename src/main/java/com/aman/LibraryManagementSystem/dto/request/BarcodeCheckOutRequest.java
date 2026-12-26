package com.aman.LibraryManagementSystem.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public class BarcodeCheckOutRequest {

    @NotBlank(message = "Item barcode is required")
    private String itemBarcode;

    private Long memberId;

    @Email(message = "Member email must be valid")
    private String memberEmail;

    public BarcodeCheckOutRequest() {}

    public BarcodeCheckOutRequest(String itemBarcode, Long memberId, String memberEmail) {
        setItemBarcode(itemBarcode);
        this.memberId = memberId;
        setMemberEmail(memberEmail);
    }

    public String getItemBarcode() {
        return itemBarcode;
    }

    public void setItemBarcode(String itemBarcode) {
        this.itemBarcode = itemBarcode != null ? itemBarcode.trim() : null;
    }

    public Long getMemberId() {
        return memberId;
    }

    public void setMemberId(Long memberId) {
        this.memberId = memberId;
    }

    public String getMemberEmail() {
        return memberEmail;
    }

    public void setMemberEmail(String memberEmail) {
        if (memberEmail == null) {
            this.memberEmail = null;
            return;
        }
        String trimmed = memberEmail.trim();
        this.memberEmail = trimmed.isEmpty() ? null : trimmed;
    }

    @AssertTrue(message = "Either memberId or memberEmail is required")
    public boolean isMemberIdentifierPresent() {
        return memberId != null || (memberEmail != null && !memberEmail.isBlank());
    }
}
