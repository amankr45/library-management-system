package com.aman.LibraryManagementSystem.controller;

import com.aman.LibraryManagementSystem.dto.request.BookBatchItemRequest;
import com.aman.LibraryManagementSystem.dto.request.BookRequest;
import com.aman.LibraryManagementSystem.dto.request.CreateBookCopiesRequest;
import com.aman.LibraryManagementSystem.dto.request.UpdateBookCopyStatusRequest;
import com.aman.LibraryManagementSystem.dto.response.BookBatchImportResponse;
import com.aman.LibraryManagementSystem.dto.response.BookCopyResponse;
import com.aman.LibraryManagementSystem.dto.response.BookPageResponse;
import com.aman.LibraryManagementSystem.dto.response.BookResponse;
import com.aman.LibraryManagementSystem.enums.BookCategory;
import com.aman.LibraryManagementSystem.enums.BookStatus;
import com.aman.LibraryManagementSystem.service.BookService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Tag(
        name = "Books",
        description = "Endpoints for managing library books"
)
@RestController
@RequestMapping("/books")
public class BookController {

    private final BookService bookService;

    public BookController(BookService bookService) {
        this.bookService = bookService;
    }

    @Operation(
            summary = "Create a book",
            description = "Adds a new book to the library catalogue."
    )
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BookResponse createBook(
            @Valid
            @RequestBody
            BookRequest request
    ) {
        return bookService.createBook(request);
    }

    @Operation(
            summary = "Get a book by ID",
            description = "Retrieves one book using its unique identifier."
    )
    @GetMapping("/{id}")
    public BookResponse getBookById(
            @PathVariable Long id
    ) {
        return bookService.getBookById(id);
    }

    @Operation(
            summary = "Get all books",
            description = """
                    Retrieves a paginated list of books with optional
                    search, category, and status filtering.
                    """
    )
    @GetMapping
    public BookPageResponse getAllBooks(

            @RequestParam(required = false)
            String search,

            @RequestParam(required = false)
            BookCategory category,

            @RequestParam(required = false)
            BookStatus status,

            @PageableDefault(
                    size = 12,
                    sort = "id",
                    direction = Sort.Direction.ASC
            )
            Pageable pageable
    ) {
        return bookService.getAllBooks(
                search,
                category,
                status,
                pageable
        );
    }

    @Operation(
            summary = "Update a book",
            description = "Updates the details of an existing book."
    )
    @PutMapping("/{id}")
    public BookResponse updateBook(
            @PathVariable Long id,
            @Valid
            @RequestBody BookRequest request
    ) {
        return bookService.updateBook(id, request);
    }

    @Operation(
            summary = "Delete a book",
            description = "Deletes an existing book using its ID."
    )
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteBook(
            @PathVariable Long id
    ) {
        bookService.deleteBook(id);
    }

    @Operation(
            summary = "Import books from CSV",
            description = "Uploads a CSV catalog file to upsert titles by ISBN, create physical copies, and report per-row errors."
    )
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BookBatchImportResponse importBooksFromCsv(
            @RequestParam("file") MultipartFile file
    ) {
        return bookService.importBooksFromCsv(file);
    }

    @Operation(
            summary = "Batch import books from JSON",
            description = "Imports a JSON array of books, upserting titles by ISBN, creating physical copies, and returning per-row errors."
    )
    @PostMapping(value = "/batch", consumes = MediaType.APPLICATION_JSON_VALUE)
    public BookBatchImportResponse importBooksBatch(
            @RequestBody List<BookBatchItemRequest> items
    ) {
        return bookService.importBooksBatch(items);
    }

    @Operation(
            summary = "List copies of a book",
            description = "Retrieves all physical copies associated with a bibliographic title."
    )
    @GetMapping("/{id}/copies")
    public List<BookCopyResponse> getBookCopies(
            @PathVariable Long id
    ) {
        return bookService.getBookCopies(id);
    }

    @Operation(
            summary = "Add copies to a book",
            description = "Creates one or more new AVAILABLE physical copies for an existing book title."
    )
    @PostMapping("/{id}/copies")
    @ResponseStatus(HttpStatus.CREATED)
    public List<BookCopyResponse> addBookCopies(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) CreateBookCopiesRequest request
    ) {
        return bookService.addBookCopies(id, request);
    }

    @Operation(
            summary = "Update a book copy status",
            description = "Updates an individual physical copy status (AVAILABLE, LOST, DAMAGED, RESERVED)."
    )
    @RequestMapping(
            value = {"/{id}/copies/{copyId}", "/{id}/copies/{copyId}/status"},
            method = {RequestMethod.PATCH, RequestMethod.PUT}
    )
    public BookCopyResponse updateBookCopyStatus(
            @PathVariable Long id,
            @PathVariable Long copyId,
            @Valid @RequestBody UpdateBookCopyStatusRequest request
    ) {
        return bookService.updateBookCopyStatus(id, copyId, request);
    }
}