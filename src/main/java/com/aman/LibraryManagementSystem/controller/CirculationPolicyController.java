package com.aman.LibraryManagementSystem.controller;

import com.aman.LibraryManagementSystem.dto.request.CirculationPolicyRequest;
import com.aman.LibraryManagementSystem.dto.response.CirculationPolicyResponse;
import com.aman.LibraryManagementSystem.enums.MembershipType;
import com.aman.LibraryManagementSystem.service.CirculationPolicyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(
        name = "Circulation Policies",
        description = "Endpoints for viewing and updating lending rules per membership tier")
@RestController
@RequestMapping("/circulation-policies")
public class CirculationPolicyController {

    private final CirculationPolicyService circulationPolicyService;

    public CirculationPolicyController(CirculationPolicyService circulationPolicyService) {
        this.circulationPolicyService = circulationPolicyService;
    }

    @Operation(
            summary = "Get all circulation policies",
            description = "Retrieves circulation policies for all membership tiers.")
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<List<CirculationPolicyResponse>> getAllPolicies() {
        return ResponseEntity.ok(circulationPolicyService.getAllPolicies());
    }

    @Operation(
            summary = "Get circulation policy by membership type",
            description = "Retrieves the circulation policy for a specific membership tier.")
    @GetMapping("/{membershipType}")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<CirculationPolicyResponse> getPolicyByMembershipType(
            @PathVariable MembershipType membershipType) {
        return ResponseEntity.ok(
                circulationPolicyService.getPolicyByMembershipType(membershipType));
    }

    @Operation(
            summary = "Update circulation policy",
            description =
                    "Updates loan duration, active loan cap, renewal rules, hold cap, and hold"
                            + " pickup window for a membership tier.")
    @PutMapping("/{membershipType}")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<CirculationPolicyResponse> updatePolicy(
            @PathVariable MembershipType membershipType,
            @Valid @RequestBody CirculationPolicyRequest request) {
        return ResponseEntity.ok(circulationPolicyService.updatePolicy(membershipType, request));
    }
}
