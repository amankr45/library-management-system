package com.aman.LibraryManagementSystem.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aman.LibraryManagementSystem.config.SecurityConfig;
import com.aman.LibraryManagementSystem.dto.request.BookRequest;
import com.aman.LibraryManagementSystem.dto.request.CreateBookCopiesRequest;
import com.aman.LibraryManagementSystem.dto.request.UpdateBookCopyStatusRequest;
import com.aman.LibraryManagementSystem.dto.response.BatchImportRowError;
import com.aman.LibraryManagementSystem.dto.response.BookBatchImportResponse;
import com.aman.LibraryManagementSystem.dto.response.BookCopyResponse;
import com.aman.LibraryManagementSystem.dto.response.BookResponse;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.enums.Role;
import com.aman.LibraryManagementSystem.exception.book.BookCopyNotFoundException;
import com.aman.LibraryManagementSystem.exception.book.InvalidBatchImportException;
import com.aman.LibraryManagementSystem.exception.book.InvalidBookCopyStatusException;
import com.aman.LibraryManagementSystem.security.CustomUserDetailsService;
import com.aman.LibraryManagementSystem.service.BookService;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@WebMvcTest(BookController.class)
@Import(SecurityConfig.class)
class BookControllerBatchAndCopyTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private BookService bookService;

    @MockitoBean private CustomUserDetailsService userDetailsService;

    private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor jwtWithRole(Role role) {
        return jwt().jwt(builder -> builder.claim("role", role.name()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Test
    void shouldCreateBookWithIsbn10XAndUnicodeAuthor() throws Exception {
        BookResponse response = new BookResponse();
        response.setId(10L);
        response.setTitle("One Hundred Years of Solitude");
        response.setAuthor("Gabriel García Márquez");
        response.setIsbn("080442957X");
        response.setCategory(BookCategory.FICTION);
        response.setStatus(BookStatus.AVAILABLE);
        response.setTotalCopies(1);
        response.setAvailableCopies(1);

        when(bookService.createBook(any(BookRequest.class))).thenReturn(response);

        mockMvc.perform(
                        post("/books")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "title": "One Hundred Years of Solitude",
                                          "author": "Gabriel García Márquez",
                                          "isbn": "0-8044-2957-X",
                                          "category": "FICTION"
                                        }
                                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isbn").value("080442957X"))
                .andExpect(jsonPath("$.author").value("Gabriel García Márquez"))
                .andExpect(jsonPath("$.totalCopies").value(1))
                .andExpect(jsonPath("$.availableCopies").value(1));
    }

    @Test
    void shouldCreateBookWithCommaSeparatedCoAuthors() throws Exception {
        BookResponse response = new BookResponse();
        response.setId(11L);
        response.setTitle("Design Patterns");
        response.setAuthor("Erich Gamma, Richard Helm");
        response.setIsbn("9780201633610");
        response.setCategory(BookCategory.PROGRAMMING);
        response.setStatus(BookStatus.AVAILABLE);
        response.setTotalCopies(2);
        response.setAvailableCopies(2);

        when(bookService.createBook(any(BookRequest.class))).thenReturn(response);

        mockMvc.perform(
                        post("/books")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "title": "Design Patterns",
                                          "author": "Erich Gamma, Richard Helm",
                                          "isbn": "978-0-201-63361-0",
                                          "category": "PROGRAMMING",
                                          "copies": 2
                                        }
                                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.author").value("Erich Gamma, Richard Helm"))
                .andExpect(jsonPath("$.totalCopies").value(2));
    }

    @Test
    void shouldImportBooksFromCsvMultipartEndpoint() throws Exception {
        BookBatchImportResponse report =
                new BookBatchImportResponse(
                        2,
                        1,
                        1,
                        1,
                        0,
                        3,
                        List.of(new BatchImportRowError(3, "bad-isbn", "Invalid ISBN")));

        when(bookService.importBooksFromCsv(any())).thenReturn(report);

        MockMultipartFile csvFile =
                new MockMultipartFile(
                        "file",
                        "catalog.csv",
                        "text/csv",
                        """
                title,author,isbn,category,copies
                Clean Code,Robert C. Martin,9780132350884,PROGRAMMING,3
                Broken Book,Author,bad-isbn,FICTION,1
                """
                                .getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/books/import").file(csvFile).with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRows").value(2))
                .andExpect(jsonPath("$.succeededRows").value(1))
                .andExpect(jsonPath("$.failedRows").value(1))
                .andExpect(jsonPath("$.titlesCreated").value(1))
                .andExpect(jsonPath("$.copiesCreated").value(3))
                .andExpect(jsonPath("$.errors[0].lineNumber").value(3))
                .andExpect(jsonPath("$.errors[0].message").value("Invalid ISBN"));
    }

    @Test
    void shouldImportBooksFromJsonBatchEndpoint() throws Exception {
        BookBatchImportResponse report = new BookBatchImportResponse(2, 2, 0, 1, 1, 5, List.of());

        when(bookService.importBooksBatch(anyList())).thenReturn(report);

        mockMvc.perform(
                        post("/books/batch")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        [
                                          {
                                            "title": "Clean Code",
                                            "author": "Robert C. Martin",
                                            "isbn": "9780132350884",
                                            "category": "PROGRAMMING",
                                            "copies": 2
                                          },
                                          {
                                            "title": "Clean Code",
                                            "author": "Robert C. Martin",
                                            "isbn": "978-0-13-235088-4",
                                            "category": "PROGRAMMING",
                                            "copies": 3
                                          }
                                        ]
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titlesCreated").value(1))
                .andExpect(jsonPath("$.existingTitlesMatched").value(1))
                .andExpect(jsonPath("$.copiesCreated").value(5));
    }

    @Test
    void shouldListAddAndUpdateBookCopies() throws Exception {
        BookCopyResponse copy1 =
                new BookCopyResponse(100L, 1L, "9780132350884-001", BookStatus.AVAILABLE);
        BookCopyResponse copy2 =
                new BookCopyResponse(101L, 1L, "9780132350884-002", BookStatus.DAMAGED);

        when(bookService.getBookCopies(1L)).thenReturn(List.of(copy1, copy2));
        when(bookService.addBookCopies(eq(1L), any(CreateBookCopiesRequest.class)))
                .thenReturn(List.of(copy1));
        when(bookService.updateBookCopyStatus(
                        eq(1L), eq(101L), any(UpdateBookCopyStatusRequest.class)))
                .thenReturn(copy2);

        mockMvc.perform(get("/books/{id}/copies", 1L).with(jwtWithRole(Role.LIBRARIAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].barcode").value("9780132350884-001"))
                .andExpect(jsonPath("$[1].status").value("DAMAGED"));

        mockMvc.perform(
                        post("/books/{id}/copies", 1L)
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        { "count": 1 }
                                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].id").value(100));

        mockMvc.perform(
                        patch("/books/{id}/copies/{copyId}", 1L, 101L)
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        { "status": "DAMAGED" }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DAMAGED"));

        verify(bookService)
                .updateBookCopyStatus(eq(1L), eq(101L), any(UpdateBookCopyStatusRequest.class));
    }

    @Test
    void shouldMapCopyAndBatchExceptionsToProperHttpStatusCodes() throws Exception {
        when(bookService.updateBookCopyStatus(eq(1L), eq(999L), any()))
                .thenThrow(new BookCopyNotFoundException(1L, 999L));

        mockMvc.perform(
                        patch("/books/{id}/copies/{copyId}", 1L, 999L)
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        { "status": "LOST" }
                                        """))
                .andExpect(status().isNotFound());

        when(bookService.updateBookCopyStatus(eq(1L), eq(100L), any()))
                .thenThrow(
                        new InvalidBookCopyStatusException(
                                "Copy status cannot be set to ISSUED directly"));

        mockMvc.perform(
                        patch("/books/{id}/copies/{copyId}", 1L, 100L)
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        { "status": "ISSUED" }
                                        """))
                .andExpect(status().isBadRequest());

        when(bookService.importBooksBatch(anyList()))
                .thenThrow(
                        new InvalidBatchImportException(
                                "Batch import exceeds maximum allowed row limit of 1000"));

        mockMvc.perform(
                        post("/books/batch")
                                .with(jwtWithRole(Role.LIBRARIAN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("[]"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldStreamBooksCatalogCsvWithFiltersAndHeaders() throws Exception {
        String csvPayload =
                "title,author,isbn,category,copies,barcode,status\r\n"
                        + "Clean Code,Robert C. Martin,9780132350884,PROGRAMMING,1,9780132350884-001,AVAILABLE\r\n";

        doAnswer(
                        invocation -> {
                            OutputStream os = invocation.getArgument(3);
                            os.write(csvPayload.getBytes(StandardCharsets.UTF_8));
                            return null;
                        })
                .when(bookService)
                .exportBooksToCsv(
                        eq("clean"),
                        eq(BookCategory.PROGRAMMING),
                        eq(BookStatus.AVAILABLE),
                        any(OutputStream.class));

        MvcResult mvcResult =
                mockMvc.perform(
                                get("/books/export")
                                        .param("search", "clean")
                                        .param("category", "PROGRAMMING")
                                        .param("status", "AVAILABLE")
                                        .with(jwtWithRole(Role.LIBRARIAN)))
                        .andExpect(request().asyncStarted())
                        .andReturn();

        mockMvc.perform(asyncDispatch(mvcResult))
                .andExpect(status().isOk())
                .andExpect(content().contentType("text/csv;charset=UTF-8"))
                .andExpect(
                        header().string(
                                        HttpHeaders.CONTENT_DISPOSITION,
                                        "attachment; filename=\"books-catalog.csv\""))
                .andExpect(content().string(csvPayload));

        verify(bookService)
                .exportBooksToCsv(
                        eq("clean"),
                        eq(BookCategory.PROGRAMMING),
                        eq(BookStatus.AVAILABLE),
                        any(OutputStream.class));
    }

    @Test
    void shouldStreamHeaderOnlyCsvForAdminWhenNoBooksMatch() throws Exception {
        String headerOnly = "title,author,isbn,category,copies,barcode,status\r\n";

        doAnswer(
                        invocation -> {
                            OutputStream os = invocation.getArgument(3);
                            os.write(headerOnly.getBytes(StandardCharsets.UTF_8));
                            return null;
                        })
                .when(bookService)
                .exportBooksToCsv(isNull(), isNull(), isNull(), any(OutputStream.class));

        MvcResult mvcResult =
                mockMvc.perform(get("/books/export").with(jwtWithRole(Role.ADMIN)))
                        .andExpect(request().asyncStarted())
                        .andReturn();

        mockMvc.perform(asyncDispatch(mvcResult))
                .andExpect(status().isOk())
                .andExpect(content().contentType("text/csv;charset=UTF-8"))
                .andExpect(content().string(headerOnly));
    }

    @Test
    void shouldDenyCatalogExportForUnauthorizedAndNonStaffRoles() throws Exception {
        mockMvc.perform(get("/books/export")).andExpect(status().isUnauthorized());

        mockMvc.perform(
                        get("/books/export")
                                .with(
                                        jwt().jwt(builder -> builder.claim("role", "MEMBER"))
                                                .authorities(
                                                        new SimpleGrantedAuthority("ROLE_MEMBER"))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(bookService);
    }
}
