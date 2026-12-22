package com.tdb.prasadam.controller;

import com.tdb.prasadam.dto.request.CreateItemRequest;
import com.tdb.prasadam.dto.request.UpdateItemRequest;
import com.tdb.prasadam.dto.response.ApiResponse;
import com.tdb.prasadam.dto.response.ItemResponse;
import com.tdb.prasadam.filter.RequestIdFilter;
import com.tdb.prasadam.service.CreatedItem;
import com.tdb.prasadam.service.ItemService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/temples/{templeId}/items")
public class ItemController {
    private final ItemService itemService;

    public ItemController(ItemService itemService) {
        this.itemService = itemService;
    }

    @PostMapping
    @PreAuthorize("@access.has(#templeId, 'ITEM_MANAGE')")
    @Operation(summary = "Add a prasadam item. Send an Idempotency-Key so a retry returns the same item instead of failing")
    public ResponseEntity<ApiResponse<ItemResponse>> create(
            @PathVariable Long templeId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody @Valid CreateItemRequest request,
            @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        CreatedItem created = itemService.create(templeId, idempotencyKey, request);
        var response = ResponseEntity.status(HttpStatus.CREATED);
        if (idempotencyKey != null) {
            response.header("Idempotent-Replayed", String.valueOf(created.replayed()));
        }
        return response.body(ApiResponse.ok(created.item(), requestId));
    }

    @GetMapping
    @Operation(summary = "List a temple's items, including inactive ones")
    public ApiResponse<List<ItemResponse>> list(@PathVariable Long templeId,
                                                @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        return ApiResponse.ok(itemService.list(templeId), requestId);
    }

    @PatchMapping("/{itemId}")
    @PreAuthorize("@access.has(#templeId, 'ITEM_MANAGE')")
    @Operation(summary = "Change an item's name, price, daily limit or active flag")
    public ApiResponse<ItemResponse> update(@PathVariable Long templeId, @PathVariable Long itemId,
                                            @RequestBody @Valid UpdateItemRequest request,
                                            @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        return ApiResponse.ok(itemService.update(templeId, itemId, request), requestId);
    }

    @DeleteMapping("/{itemId}/daily-limit")
    @PreAuthorize("@access.has(#templeId, 'ITEM_MANAGE')")
    @Operation(summary = "Remove an item's daily limit. Dates with their own limit keep it")
    public ApiResponse<ItemResponse> removeDailyLimit(@PathVariable Long templeId, @PathVariable Long itemId,
                                                      @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        return ApiResponse.ok(itemService.removeDailyLimit(templeId, itemId), requestId);
    }
}
