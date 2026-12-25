package com.aman.LibraryManagementSystem.controller;

import com.aman.LibraryManagementSystem.dto.request.FinePaymentRequest;
import com.aman.LibraryManagementSystem.dto.request.WaiveFineRequest;
import com.aman.LibraryManagementSystem.dto.response.FinePageResponse;
import com.aman.LibraryManagementSystem.dto.response.FineResponse;
import com.aman.LibraryManagementSystem.enums.FineStatus;
import com.aman.LibraryManagementSystem.service.FineService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Fines", description = "Endpoints for listing and settling overdue circulation fines")
@RestController
@RequestMapping("/fines")
public class FineController {

    private final FineService fineService;

    public FineController(FineService fineService) {
        this.fineService = fineService;
    }

    @Operation(
            summary = "Get fines",
            description =
                    "Retrieves a paginated list of fines with optional memberId and status filtering.")
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<FinePageResponse> getFines(
            @RequestParam(required = false) Long memberId,
            @RequestParam(required = false) FineStatus status,
            @PageableDefault(size = 20, sort = "assessedDate", direction = Sort.Direction.DESC)
                    Pageable pageable) {
        FinePageResponse response = fineService.getFines(memberId, status, pageable);
        return ResponseEntity.ok(response);
    }

    @Operation(
            summary = "Get fine by ID",
            description = "Retrieves a single fine ledger entry by its ID.")
    @GetMapping("/{fineId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<FineResponse> getFineById(@PathVariable Long fineId) {
        FineResponse response = fineService.getFineById(fineId);
        return ResponseEntity.ok(response);
    }

    @Operation(
            summary = "Pay a fine",
            description = "Marks an unpaid fine as PAID and records the settlement date.")
    @PutMapping("/{fineId}/pay")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<FineResponse> payFine(@PathVariable Long fineId) {
        FineResponse response = fineService.payFine(fineId);
        return ResponseEntity.ok(response);
    }

    @Operation(
            summary = "Record a payment toward a fine",
            description =
                    "Applies a partial or full payment to an unpaid fine and settles it when the"
                            + " remaining balance reaches zero.")
    @PostMapping("/{fineId}/payments")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<FineResponse> recordPayment(
            @PathVariable Long fineId, @Valid @RequestBody FinePaymentRequest request) {
        FineResponse response = fineService.recordPayment(fineId, request.getAmount());
        return ResponseEntity.ok(response);
    }

    @Operation(
            summary = "Waive a fine",
            description =
                    "Marks an unpaid fine as WAIVED with an optional reason and records the settlement date.")
    @PutMapping("/{fineId}/waive")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<FineResponse> waiveFine(
            @PathVariable Long fineId,
            @Valid @RequestBody(required = false) WaiveFineRequest request) {
        String reason = request != null ? request.getReason() : null;
        FineResponse response = fineService.waiveFine(fineId, reason);
        return ResponseEntity.ok(response);
    }
}
