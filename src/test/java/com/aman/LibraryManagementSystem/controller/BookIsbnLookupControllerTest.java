package com.aman.LibraryManagementSystem.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aman.LibraryManagementSystem.config.SecurityConfig;
import com.aman.LibraryManagementSystem.dto.response.BookIsbnLookupResponse;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.Role;
import com.aman.LibraryManagementSystem.exception.book.InvalidIsbnException;
import com.aman.LibraryManagementSystem.exception.book.IsbnLookupUpstreamException;
import com.aman.LibraryManagementSystem.exception.book.IsbnMetadataNotFoundException;
import com.aman.LibraryManagementSystem.security.CustomUserDetailsService;
import com.aman.LibraryManagementSystem.service.BookService;
import com.aman.LibraryManagementSystem.service.IsbnLookupService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(BookController.class)
@Import(SecurityConfig.class)
class BookIsbnLookupControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private BookService bookService;

    @MockitoBean private IsbnLookupService isbnLookupService;

    @MockitoBean private CustomUserDetailsService userDetailsService;

    private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor jwtWithRole(Role role) {
        return jwt().jwt(builder -> builder.claim("role", role.name()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Test
    void shouldReturnMetadataPreviewForLibrarian() throws Exception {
        BookIsbnLookupResponse response =
                new BookIsbnLookupResponse(
                        "9780132350884",
                        "Clean Code",
                        "Robert C. Martin",
                        BookCategory.PROGRAMMING,
                        "Prentice Hall",
                        2008,
                        false,
                        null,
                        "OPEN_LIBRARY");

        when(isbnLookupService.lookupByIsbn("978-0-13-235088-4")).thenReturn(response);

        mockMvc.perform(
                        get("/books/isbn/{isbn}/lookup", "978-0-13-235088-4")
                                .with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.normalizedIsbn").value("9780132350884"))
                .andExpect(jsonPath("$.title").value("Clean Code"))
                .andExpect(jsonPath("$.author").value("Robert C. Martin"))
                .andExpect(jsonPath("$.suggestedCategory").value("PROGRAMMING"))
                .andExpect(jsonPath("$.publisher").value("Prentice Hall"))
                .andExpect(jsonPath("$.publishYear").value(2008))
                .andExpect(jsonPath("$.alreadyInCatalog").value(false))
                .andExpect(jsonPath("$.existingBookId").isEmpty())
                .andExpect(jsonPath("$.source").value("OPEN_LIBRARY"));

        verify(isbnLookupService).lookupByIsbn("978-0-13-235088-4");
    }

    @Test
    void shouldReturnLocalCatalogMatchForAdmin() throws Exception {
        BookIsbnLookupResponse response =
                new BookIsbnLookupResponse(
                        "080442957X",
                        "One Hundred Years of Solitude",
                        "Gabriel García Márquez",
                        BookCategory.FICTION,
                        "Harper & Row",
                        1970,
                        true,
                        7L,
                        "OPEN_LIBRARY");

        when(isbnLookupService.lookupByIsbn("0-8044-2957-X")).thenReturn(response);

        mockMvc.perform(
                        get("/books/isbn/{isbn}/lookup", "0-8044-2957-X")
                                .with(jwtWithRole(Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.normalizedIsbn").value("080442957X"))
                .andExpect(jsonPath("$.alreadyInCatalog").value(true))
                .andExpect(jsonPath("$.existingBookId").value(7));
    }

    @Test
    void shouldReturnBadRequestOnInvalidIsbn() throws Exception {
        when(isbnLookupService.lookupByIsbn("invalid-isbn"))
                .thenThrow(new InvalidIsbnException("Invalid ISBN: invalid-isbn"));

        mockMvc.perform(
                        get("/books/isbn/{isbn}/lookup", "invalid-isbn")
                                .with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Invalid ISBN: invalid-isbn"))
                .andExpect(jsonPath("$.path").value("/books/isbn/invalid-isbn/lookup"));
    }

    @Test
    void shouldReturnNotFoundWhenOpenLibraryHasNoRecord() throws Exception {
        when(isbnLookupService.lookupByIsbn("9780132350884"))
                .thenThrow(new IsbnMetadataNotFoundException("9780132350884"));

        mockMvc.perform(
                        get("/books/isbn/{isbn}/lookup", "9780132350884")
                                .with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("No metadata found for ISBN: 9780132350884"))
                .andExpect(jsonPath("$.path").value("/books/isbn/9780132350884/lookup"));
    }

    @Test
    void shouldReturnGatewayTimeoutWhenUpstreamTimesOut() throws Exception {
        when(isbnLookupService.lookupByIsbn("9780132350884"))
                .thenThrow(
                        new IsbnLookupUpstreamException(
                                HttpStatus.GATEWAY_TIMEOUT,
                                "Open Library metadata lookup timed out."));

        mockMvc.perform(
                        get("/books/isbn/{isbn}/lookup", "9780132350884")
                                .with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.status").value(504))
                .andExpect(jsonPath("$.error").value("Gateway Timeout"))
                .andExpect(jsonPath("$.message").value("Open Library metadata lookup timed out."))
                .andExpect(jsonPath("$.path").value("/books/isbn/9780132350884/lookup"));
    }

    @Test
    void shouldReturnBadGatewayWhenUpstreamFails() throws Exception {
        when(isbnLookupService.lookupByIsbn("9780132350884"))
                .thenThrow(
                        new IsbnLookupUpstreamException(
                                HttpStatus.BAD_GATEWAY,
                                "Failed to retrieve metadata from Open Library."));

        mockMvc.perform(
                        get("/books/isbn/{isbn}/lookup", "9780132350884")
                                .with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.status").value(502))
                .andExpect(jsonPath("$.error").value("Bad Gateway"))
                .andExpect(
                        jsonPath("$.message")
                                .value("Failed to retrieve metadata from Open Library."));
    }

    @Test
    void shouldReturnUnauthorizedWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/books/isbn/{isbn}/lookup", "9780132350884"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(isbnLookupService);
    }

    @Test
    void shouldReturnForbiddenForUnauthorizedRole() throws Exception {
        mockMvc.perform(
                        get("/books/isbn/{isbn}/lookup", "9780132350884")
                                .with(
                                        jwt().jwt(builder -> builder.claim("role", "MEMBER"))
                                                .authorities(
                                                        new SimpleGrantedAuthority("ROLE_MEMBER"))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(isbnLookupService);
    }
}
