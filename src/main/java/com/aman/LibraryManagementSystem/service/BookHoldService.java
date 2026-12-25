package com.aman.LibraryManagementSystem.service;

import com.aman.LibraryManagementSystem.dto.request.CreateHoldRequest;
import com.aman.LibraryManagementSystem.dto.response.BookHoldResponse;
import com.aman.LibraryManagementSystem.entity.BookCopy;
import com.aman.LibraryManagementSystem.entity.BookHold;
import com.aman.LibraryManagementSystem.enums.HoldStatus;
import java.util.List;
import java.util.Optional;

public interface BookHoldService {

    BookHoldResponse createHold(CreateHoldRequest request);

    BookHoldResponse getHoldById(Long holdId);

    List<BookHoldResponse> getHolds(Long bookId, Long memberId, HoldStatus status);

    List<BookHoldResponse> getHoldsByBook(Long bookId, HoldStatus status);

    List<BookHoldResponse> getHoldsByMember(Long memberId, HoldStatus status);

    BookHoldResponse cancelHold(Long holdId);

    int expireOverdueHolds();

    Optional<BookHold> trapNextHoldForCopy(BookCopy copy);

    Optional<BookHold> findReadyHoldForCopyAndMember(Long copyId, Long memberId);

    Optional<BookHold> findReadyHoldForBookAndMember(Long bookId, Long memberId);

    void fulfillHold(BookHold hold);

    boolean hasActiveHoldByOtherMember(Long bookId, Long memberId);
}
