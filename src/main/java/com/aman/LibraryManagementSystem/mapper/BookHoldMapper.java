package com.aman.LibraryManagementSystem.mapper;

import com.aman.LibraryManagementSystem.dto.response.BookHoldResponse;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.entity.BookHold;
import org.springframework.stereotype.Component;

@Component
public class BookHoldMapper {

    public BookHoldResponse toResponse(BookHold hold, Integer queuePosition) {
        if (hold == null) {
            return null;
        }

        BookCopy copy = hold.getBookCopy();
        return new BookHoldResponse(
                hold.getId(),
                hold.getBook() != null ? hold.getBook().getId() : null,
                hold.getBook() != null ? hold.getBook().getTitle() : null,
                copy != null ? copy.getId() : null,
                copy != null ? copy.getBarcode() : null,
                hold.getMember() != null ? hold.getMember().getId() : null,
                hold.getMember() != null ? hold.getMember().getName() : null,
                hold.getStatus(),
                queuePosition,
                hold.getPlacedAt(),
                hold.getReadyAt(),
                hold.getPickupExpiresAt(),
                hold.getFulfilledAt(),
                hold.getCancelledAt());
    }
}
