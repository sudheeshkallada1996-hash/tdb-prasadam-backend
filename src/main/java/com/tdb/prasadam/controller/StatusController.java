package com.tdb.prasadam.controller;

import com.tdb.prasadam.dto.response.ApiResponse;
import com.tdb.prasadam.dto.response.ServiceInfo;
import com.tdb.prasadam.filter.RequestIdFilter;
import com.tdb.prasadam.service.StatusService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class StatusController {
    private final StatusService statusService;

    public StatusController(StatusService statusService) {
        this.statusService = statusService;
    }

    @GetMapping("/api/v1/status")
    @Operation(summary = "Get the service name and current business date in India")
    public ApiResponse<ServiceInfo> status(@RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        return ApiResponse.ok(statusService.getStatus(), requestId);
    }
}
