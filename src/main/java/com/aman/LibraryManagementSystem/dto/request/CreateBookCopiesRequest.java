package com.aman.LibraryManagementSystem.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.util.List;

public class CreateBookCopiesRequest {

    @Min(value = 1, message = "Copy count must be at least 1")
    @Max(value = 1000, message = "Copy count must not exceed 1000")
    private Integer count;

    private List<String> barcodes;

    public CreateBookCopiesRequest() {
    }

    public CreateBookCopiesRequest(Integer count) {
        this.count = count;
    }

    public CreateBookCopiesRequest(Integer count, List<String> barcodes) {
        this.count = count;
        this.barcodes = barcodes;
    }

    public Integer getCount() {
        return count;
    }

    public void setCount(Integer count) {
        this.count = count;
    }

    public List<String> getBarcodes() {
        return barcodes;
    }

    public void setBarcodes(List<String> barcodes) {
        this.barcodes = barcodes;
    }
}
