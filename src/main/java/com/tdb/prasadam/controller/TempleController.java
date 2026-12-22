package com.tdb.prasadam.controller;

import com.tdb.prasadam.filter.RequestIdFilter;
import com.tdb.prasadam.dto.response.ApiResponse;
import com.tdb.prasadam.dto.response.TempleResponse;
import com.tdb.prasadam.security.CurrentUser;
import com.tdb.prasadam.service.TempleService;
import io.swagger.v3.oas.annotations.Operation;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TempleController {
    private final TempleService templeService;

    public TempleController(TempleService templeService) {
        this.templeService = templeService;
    }

    @GetMapping("/api/v1/temples")
    @Operation(summary = "List temples, their counters and what you may do at each")
    public ApiResponse<List<TempleResponse>> list(@AuthenticationPrincipal CurrentUser user,
                                                  @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        return ApiResponse.ok(templeService.list(user.accountId()), requestId);
    }
}
