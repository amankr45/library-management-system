package com.aman.LibraryManagementSystem.dto.request;

import jakarta.validation.constraints.NotBlank;

public class BarcodeCheckInRequest {

    @NotBlank(message = "Item barcode is required")
    private String itemBarcode;

    public BarcodeCheckInRequest() {}

    public BarcodeCheckInRequest(String itemBarcode) {
        setItemBarcode(itemBarcode);
    }

    public String getItemBarcode() {
        return itemBarcode;
    }

    public void setItemBarcode(String itemBarcode) {
        this.itemBarcode = itemBarcode != null ? itemBarcode.trim() : null;
    }
}
