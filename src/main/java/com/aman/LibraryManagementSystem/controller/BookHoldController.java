package com.aman.LibraryManagementSystem.controller;

import com.aman.LibraryManagementSystem.dto.request.CreateHoldRequest;
import com.aman.LibraryManagementSystem.dto.response.BookHoldResponse;
import com.aman.LibraryManagementSystem.enums.HoldStatus;
import com.aman.LibraryManagementSystem.service.BookHoldService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Book Holds", description = "Endpoints for placing, viewing, and cancelling book holds")
@RestController
@RequestMapping("/holds")
public class BookHoldController {

    private final BookHoldService bookHoldService;

    public BookHoldController(BookHoldService bookHoldService) {
        this.bookHoldService = bookHoldService;
    }

    @Operation(
            summary = "Create a book hold",
            description =
                    "Places a member into the FIFO hold queue for a title when no copies are"
                            + " currently available.")
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<BookHoldResponse> createHold(
            @Valid @RequestBody CreateHoldRequest request) {
        BookHoldResponse response = bookHoldService.createHold(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(
            summary = "List book holds",
            description =
                    "Retrieves book holds with optional bookId, memberId, and status filtering,"
                            + " including FIFO queue positions.")
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<List<BookHoldResponse>> getHolds(
            @RequestParam(required = false) Long bookId,
            @RequestParam(required = false) Long memberId,
            @RequestParam(required = false) HoldStatus status) {
        return ResponseEntity.ok(bookHoldService.getHolds(bookId, memberId, status));
    }

    @Operation(
            summary = "List holds by book",
            description = "Retrieves holds for a specific book ordered FIFO with queue positions.")
    @GetMapping("/book/{bookId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<List<BookHoldResponse>> getHoldsByBook(
            @PathVariable Long bookId, @RequestParam(required = false) HoldStatus status) {
        return ResponseEntity.ok(bookHoldService.getHoldsByBook(bookId, status));
    }

    @Operation(
            summary = "List holds by member",
            description = "Retrieves holds for a specific member with current queue positions.")
    @GetMapping("/member/{memberId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<List<BookHoldResponse>> getHoldsByMember(
            @PathVariable Long memberId, @RequestParam(required = false) HoldStatus status) {
        return ResponseEntity.ok(bookHoldService.getHoldsByMember(memberId, status));
    }

    @Operation(
            summary = "Get hold by ID",
            description = "Retrieves a single hold record and its current FIFO queue position.")
    @GetMapping("/{holdId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<BookHoldResponse> getHoldById(@PathVariable Long holdId) {
        return ResponseEntity.ok(bookHoldService.getHoldById(holdId));
    }

    @Operation(
            summary = "Cancel a book hold",
            description =
                    "Cancels an active QUEUED or READY_FOR_PICKUP hold, promoting the next queued"
                            + " patron or releasing the copy if needed.")
    @RequestMapping(
            value = "/{holdId}/cancel",
            method = {RequestMethod.PUT, RequestMethod.POST})
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<BookHoldResponse> cancelHold(@PathVariable Long holdId) {
        return ResponseEntity.ok(bookHoldService.cancelHold(holdId));
    }
}
