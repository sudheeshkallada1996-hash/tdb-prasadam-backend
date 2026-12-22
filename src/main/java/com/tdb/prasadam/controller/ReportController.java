package com.tdb.prasadam.controller;

import com.tdb.prasadam.dto.response.ApiResponse;
import com.tdb.prasadam.dto.response.CollectionReportResponse;
import com.tdb.prasadam.filter.RequestIdFilter;
import com.tdb.prasadam.service.CollectionReportService;
import io.swagger.v3.oas.annotations.Operation;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/temples/{templeId}/reports")
public class ReportController {
    private final CollectionReportService collectionReportService;

    public ReportController(CollectionReportService collectionReportService) {
        this.collectionReportService = collectionReportService;
    }

    @GetMapping("/collection")
    @PreAuthorize("@access.has(#templeId, 'REPORT_VIEW')")
    @Operation(summary = "Daily collection: units and amount per item for orders placed on a date in India. Cancelled orders are left out")
    public ApiResponse<CollectionReportResponse> collection(
            @PathVariable Long templeId, @RequestParam @DateTimeFormat(iso = ISO.DATE) LocalDate date,
            @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        return ApiResponse.ok(collectionReportService.daily(templeId, date), requestId);
    }
}
