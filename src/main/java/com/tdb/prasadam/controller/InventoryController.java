package com.tdb.prasadam.controller;

import com.tdb.prasadam.dto.request.SetLimitRequest;
import com.tdb.prasadam.dto.response.ApiResponse;
import com.tdb.prasadam.dto.response.StockResponse;
import com.tdb.prasadam.filter.RequestIdFilter;
import com.tdb.prasadam.service.InventoryService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/temples/{templeId}/inventory")
public class InventoryController {
    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    @Operation(summary = "Show the limit, booked and available units of every item for a collection date")
    public ApiResponse<List<StockResponse>> list(@PathVariable Long templeId,
                                                 @RequestParam @DateTimeFormat(iso = ISO.DATE) LocalDate date,
                                                 @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        return ApiResponse.ok(inventoryService.list(templeId, date), requestId);
    }

    @PutMapping("/{itemId}/{date}/limit")
    @PreAuthorize("@access.has(#templeId, 'ITEM_MANAGE')")
    @Operation(summary = "Set an item's limit for one date, in place of its daily limit. Zero closes bookings")
    public ApiResponse<StockResponse> setLimit(@PathVariable Long templeId, @PathVariable Long itemId,
                                               @PathVariable @DateTimeFormat(iso = ISO.DATE) LocalDate date,
                                               @RequestBody @Valid SetLimitRequest request,
                                               @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        return ApiResponse.ok(inventoryService.setLimit(templeId, itemId, date, request.dailyLimit()), requestId);
    }

    @DeleteMapping("/{itemId}/{date}/limit")
    @PreAuthorize("@access.has(#templeId, 'ITEM_MANAGE')")
    @Operation(summary = "Remove the date's own limit so the item's daily limit applies again")
    public ApiResponse<StockResponse> removeLimit(@PathVariable Long templeId, @PathVariable Long itemId,
                                                  @PathVariable @DateTimeFormat(iso = ISO.DATE) LocalDate date,
                                                  @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        return ApiResponse.ok(inventoryService.removeLimit(templeId, itemId, date), requestId);
    }
}
