package com.tdb.prasadam.controller;

import com.tdb.prasadam.dto.request.OrderSearchRequest;
import com.tdb.prasadam.dto.request.PlaceOrderRequest;
import com.tdb.prasadam.dto.response.ApiResponse;
import com.tdb.prasadam.dto.response.OrderResponse;
import com.tdb.prasadam.dto.response.OrderSummaryResponse;
import com.tdb.prasadam.dto.response.PageResponse;
import com.tdb.prasadam.filter.RequestIdFilter;
import com.tdb.prasadam.service.OrderService;
import com.tdb.prasadam.service.PlacedOrder;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/temples/{templeId}/orders")
public class OrderController {
    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @Operation(summary = "Place a pre-order. Send an Idempotency-Key so a retry returns the same order instead of booking again")
    public ResponseEntity<ApiResponse<OrderResponse>> place(
            @PathVariable Long templeId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody @Valid PlaceOrderRequest request,
            @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        PlacedOrder placed = orderService.place(templeId, idempotencyKey, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .header("Idempotent-Replayed", String.valueOf(placed.replayed()))
                .body(ApiResponse.ok(placed.order(), requestId));
    }

    @PostMapping("/{orderId}/cancel")
    @Operation(summary = "Cancel a confirmed order and free its daily limit. Cancelling again changes nothing")
    public ApiResponse<OrderResponse> cancel(@PathVariable Long templeId, @PathVariable Long orderId,
                                             @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        return ApiResponse.ok(orderService.cancel(templeId, orderId), requestId);
    }

    @GetMapping
    @Operation(summary = "Search a temple's orders by collection date, status and phone, newest first")
    public ApiResponse<PageResponse<OrderSummaryResponse>> search(
            @PathVariable Long templeId, @ParameterObject @Valid OrderSearchRequest request,
            @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        return ApiResponse.ok(orderService.search(templeId, request), requestId);
    }

    @GetMapping("/{orderId}")
    @Operation(summary = "Get an order by ID")
    public ApiResponse<OrderResponse> get(@PathVariable Long templeId, @PathVariable Long orderId,
                                          @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        return ApiResponse.ok(orderService.get(templeId, orderId), requestId);
    }
}
