package com.aman.LibraryManagementSystem.repository;

import com.aman.LibraryManagementSystem.enums.BookStatus;

public record BookCopyStatusCount(Long bookId, BookStatus status, long copyCount) {}
