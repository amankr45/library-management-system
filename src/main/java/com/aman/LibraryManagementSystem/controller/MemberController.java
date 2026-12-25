package com.aman.LibraryManagementSystem.controller;

import com.aman.LibraryManagementSystem.dto.request.MemberRequest;
import com.aman.LibraryManagementSystem.dto.request.MemberStatusUpdateRequest;
import com.aman.LibraryManagementSystem.dto.response.CursorPageResponse;
import com.aman.LibraryManagementSystem.dto.response.MemberBalanceResponse;
import com.aman.LibraryManagementSystem.dto.response.MemberResponse;
import com.aman.LibraryManagementSystem.dto.response.PageResponse;
import com.aman.LibraryManagementSystem.service.MemberService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Members", description = "Endpoints for managing library members")
@RestController
@RequestMapping("/members")
public class MemberController {
    private final MemberService memberService;

    public MemberController(MemberService memberService) {
        this.memberService = memberService;
    }

    @Operation(summary = "Create a member", description = "Registers a new library member.")
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    @ResponseStatus(HttpStatus.CREATED)
    public MemberResponse createMember(@Valid @RequestBody MemberRequest request) {
        return memberService.createMember(request);
    }

    @Operation(
            summary = "Get a member by ID",
            description = "Retrieves one member using their unique identifier.")
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public MemberResponse getMemberById(@PathVariable Long id) {
        return memberService.getMemberById(id);
    }

    @Operation(
            summary = "Get member balance summary",
            description =
                    "Retrieves unpaid fine balance, unpaid fine count, overdue loan count,"
                            + " blocking threshold, and checkout eligibility status for a member.")
    @GetMapping("/{id}/balance")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public MemberBalanceResponse getMemberBalance(@PathVariable Long id) {
        return memberService.getMemberBalance(id);
    }

    @Operation(
            summary = "Get all members",
            description =
                    """
                    Retrieves a paginated list of registered library members
                    wrapped in a PageResponse envelope (content, page, size,
                    totalElements, totalPages, first, last). Supports standard
                    page, size (default 20, max 100), and sort query parameters.
                    """)
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public PageResponse<MemberResponse> getAllMembers(
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.ASC)
                    Pageable pageable) {
        return memberService.getAllMembers(pageable);
    }

    @Operation(
            summary = "Get all members (cursor-paginated)",
            description =
                    "Retrieves a keyset cursor-paginated slice of registered library members"
                            + " ordered by ascending ID.")
    @GetMapping(params = "cursor")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public CursorPageResponse<MemberResponse> getAllMembersByCursor(
            @Parameter(
                            description =
                                    "Opaque cursor token returned as nextCursor from a previous"
                                            + " response")
                    @RequestParam
                    String cursor,
            @Parameter(
                            description =
                                    "Maximum number of items to return (default 20, capped at 100)")
                    @RequestParam(required = false)
                    Integer limit) {
        return memberService.getAllMembers(cursor, limit);
    }

    @Operation(
            summary = "Get first page of members (cursor-paginated)",
            description =
                    "Retrieves the first keyset cursor-paginated slice of registered library"
                            + " members ordered by ascending ID.")
    @GetMapping(params = {"limit", "!cursor"})
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public CursorPageResponse<MemberResponse> getAllMembersByLimit(
            @Parameter(
                            description =
                                    "Maximum number of items to return (default 20, capped at 100)")
                    @RequestParam
                    Integer limit) {
        return memberService.getAllMembers(null, limit);
    }

    @Operation(
            summary = "Update a member",
            description = "Updates the details of an existing member.")
    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public MemberResponse updateMember(
            @PathVariable Long id, @Valid @RequestBody MemberRequest request) {

        return memberService.updateMember(id, request);
    }

    @Operation(
            summary = "Update member status",
            description =
                    "Transitions a member account status between ACTIVE, INACTIVE, and SUSPENDED.")
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public MemberResponse updateMemberStatus(
            @PathVariable Long id, @Valid @RequestBody MemberStatusUpdateRequest request) {

        return memberService.updateMemberStatus(id, request.getStatus());
    }

    @Operation(summary = "Delete a member", description = "Deletes a member using their ID.")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMember(@PathVariable Long id) {
        memberService.deleteMember(id);
    }
}
