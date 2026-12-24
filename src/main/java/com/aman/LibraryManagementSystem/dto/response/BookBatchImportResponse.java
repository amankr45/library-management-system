package com.aman.LibraryManagementSystem.dto.response;

import java.util.List;

public class BookBatchImportResponse {

    private int totalRows;
    private int succeededRows;
    private int failedRows;
    private int titlesCreated;
    private int existingTitlesMatched;
    private int copiesCreated;
    private List<BatchImportRowError> errors;

    public BookBatchImportResponse() {
    }

    public BookBatchImportResponse(
            int totalRows,
            int succeededRows,
            int failedRows,
            int titlesCreated,
            int existingTitlesMatched,
            int copiesCreated,
            List<BatchImportRowError> errors
    ) {
        this.totalRows = totalRows;
        this.succeededRows = succeededRows;
        this.failedRows = failedRows;
        this.titlesCreated = titlesCreated;
        this.existingTitlesMatched = existingTitlesMatched;
        this.copiesCreated = copiesCreated;
        this.errors = errors;
    }

    public int getTotalRows() {
        return totalRows;
    }

    public void setTotalRows(int totalRows) {
        this.totalRows = totalRows;
    }

    public int getSucceededRows() {
        return succeededRows;
    }

    public void setSucceededRows(int succeededRows) {
        this.succeededRows = succeededRows;
    }

    public int getFailedRows() {
        return failedRows;
    }

    public void setFailedRows(int failedRows) {
        this.failedRows = failedRows;
    }

    public int getTitlesCreated() {
        return titlesCreated;
    }

    public void setTitlesCreated(int titlesCreated) {
        this.titlesCreated = titlesCreated;
    }

    public int getExistingTitlesMatched() {
        return existingTitlesMatched;
    }

    public void setExistingTitlesMatched(int existingTitlesMatched) {
        this.existingTitlesMatched = existingTitlesMatched;
    }

    public int getCopiesCreated() {
        return copiesCreated;
    }

    public void setCopiesCreated(int copiesCreated) {
        this.copiesCreated = copiesCreated;
    }

    public List<BatchImportRowError> getErrors() {
        return errors;
    }

    public void setErrors(List<BatchImportRowError> errors) {
        this.errors = errors;
    }
}
