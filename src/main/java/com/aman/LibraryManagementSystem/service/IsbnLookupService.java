package com.aman.LibraryManagementSystem.service;

import com.aman.LibraryManagementSystem.dto.response.BookIsbnLookupResponse;

public interface IsbnLookupService {

    BookIsbnLookupResponse lookupByIsbn(String isbn);
}
