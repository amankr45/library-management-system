package com.aman.LibraryManagementSystem.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Cursor-paginated slice of items")
public class CursorPageResponse<T> {

    @Schema(description = "Items in the current slice")
    private List<T> content;

    @Schema(description = "Number of items returned in this slice", example = "20")
    private int size;

    @Schema(description = "Whether more items are available after this slice", example = "true")
    private boolean hasNext;

    @Schema(
            description = "Opaque cursor token to pass as the cursor query parameter for the next slice; null when hasNext is false",
            nullable = true
    )
    private String nextCursor;

    public CursorPageResponse() {
    }

    public CursorPageResponse(
            List<T> content,
            int size,
            boolean hasNext,
            String nextCursor
    ) {
        this.content = content;
        this.size = size;
        this.hasNext = hasNext;
        this.nextCursor = nextCursor;
    }

    public List<T> getContent() {
        return content;
    }

    public void setContent(List<T> content) {
        this.content = content;
    }

    public int getSize() {
        return size;
    }

    public void setSize(int size) {
        this.size = size;
    }

    public boolean isHasNext() {
        return hasNext;
    }

    public void setHasNext(boolean hasNext) {
        this.hasNext = hasNext;
    }

    public String getNextCursor() {
        return nextCursor;
    }

    public void setNextCursor(String nextCursor) {
        this.nextCursor = nextCursor;
    }
}
