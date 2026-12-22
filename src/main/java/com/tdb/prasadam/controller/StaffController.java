package com.tdb.prasadam.controller;

import com.tdb.prasadam.dto.request.GrantRoleRequest;
import com.tdb.prasadam.dto.response.ApiResponse;
import com.tdb.prasadam.dto.response.StaffResponse;
import com.tdb.prasadam.filter.RequestIdFilter;
import com.tdb.prasadam.security.CurrentUser;
import com.tdb.prasadam.service.GrantedRole;
import com.tdb.prasadam.service.StaffService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/temples/{templeId}/staff")
@PreAuthorize("@access.has(#templeId, 'STAFF_MANAGE')")
public class StaffController {
    private final StaffService staffService;

    public StaffController(StaffService staffService) {
        this.staffService = staffService;
    }

    @GetMapping
    @Operation(summary = "List the staff roles at a temple. Admin only")
    public ApiResponse<List<StaffResponse>> list(@PathVariable Long templeId,
                                                 @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        return ApiResponse.ok(staffService.list(templeId), requestId);
    }

    @PostMapping
    @Operation(summary = "Give a phone number a role at a temple. Admin only")
    public ResponseEntity<ApiResponse<StaffResponse>> grant(
            @PathVariable Long templeId, @RequestBody @Valid GrantRoleRequest request,
            @AuthenticationPrincipal CurrentUser user,
            @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        GrantedRole granted = staffService.grant(templeId, request, user.accountId());
        return ResponseEntity.status(granted.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(ApiResponse.ok(granted.staff(), requestId));
    }

    @DeleteMapping("/{assignmentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove a role. It takes effect immediately. Admin only")
    public void revoke(@PathVariable Long templeId, @PathVariable Long assignmentId) {
        staffService.revoke(templeId, assignmentId);
    }
}
