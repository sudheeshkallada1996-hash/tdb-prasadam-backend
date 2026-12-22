package com.tdb.prasadam.controller;

import com.tdb.prasadam.dto.request.OrderSearchRequest;
import com.tdb.prasadam.dto.request.PlaceOrderRequest;
import com.tdb.prasadam.dto.response.ApiResponse;
import com.tdb.prasadam.dto.response.OrderResponse;
import com.tdb.prasadam.dto.response.OrderSummaryResponse;
import com.tdb.prasadam.dto.response.PageResponse;
import com.tdb.prasadam.exception.BusinessException;
import com.tdb.prasadam.exception.ResourceNotFoundException;
import com.tdb.prasadam.filter.RequestIdFilter;
import com.tdb.prasadam.security.CurrentUser;
import com.tdb.prasadam.security.Permission;
import com.tdb.prasadam.security.TempleAccess;
import com.tdb.prasadam.service.OrderService;
import com.tdb.prasadam.service.PlacedOrder;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.util.Map;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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

    private final TempleAccess access;

    public OrderController(OrderService orderService, TempleAccess access) {
        this.orderService = orderService;
        this.access = access;
    }

    @PostMapping
    @Operation(summary = "Place a pre-order. Send an Idempotency-Key so a retry returns the same order instead of booking again")
    public ResponseEntity<ApiResponse<OrderResponse>> place(
            @PathVariable Long templeId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody @Valid PlaceOrderRequest request,
            @AuthenticationPrincipal CurrentUser user,
            @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        if (!access.has(templeId, Permission.ORDER_BOOK_FOR_OTHERS) && !user.owns(request.phone())) {
            throw onlyOwnPhone();
        }
        PlacedOrder placed = orderService.place(templeId, idempotencyKey, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .header("Idempotent-Replayed", String.valueOf(placed.replayed()))
                .body(ApiResponse.ok(placed.order(), requestId));
    }

    @PostMapping("/{orderId}/cancel")
    @PreAuthorize("@access.has(#templeId, 'ORDER_CANCEL')")
    @Operation(summary = "Cancel a confirmed order and free its daily limit. Cancelling again changes nothing")
    public ApiResponse<OrderResponse> cancel(@PathVariable Long templeId, @PathVariable Long orderId,
                                             @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        return ApiResponse.ok(orderService.cancel(templeId, orderId), requestId);
    }

    @GetMapping
    @Operation(summary = "Search a temple's orders by collection date, status and phone, newest first")
    public ApiResponse<PageResponse<OrderSummaryResponse>> search(
            @PathVariable Long templeId, @ParameterObject @Valid OrderSearchRequest request,
            @AuthenticationPrincipal CurrentUser user,
            @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        if (!access.has(templeId, Permission.ORDER_VIEW_ALL)) {
            if (request.phone() != null && !user.owns(request.phone())) {
                throw onlyOwnPhone();
            }
            request = request.withPhone(user.phone());
        }
        return ApiResponse.ok(orderService.search(templeId, request), requestId);
    }

    @GetMapping("/{orderId}")
    @Operation(summary = "Get an order by ID")
    public ApiResponse<OrderResponse> get(@PathVariable Long templeId, @PathVariable Long orderId,
                                          @AuthenticationPrincipal CurrentUser user,
                                          @RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        OrderResponse order = orderService.get(templeId, orderId);
        // Someone else's order looks the same as a missing one, so order ids cannot be probed.
        if (!access.has(templeId, Permission.ORDER_VIEW_ALL) && !user.owns(order.phone())) {
            throw new ResourceNotFoundException("Order not found");
        }
        return ApiResponse.ok(order, requestId);
    }

    private static BusinessException onlyOwnPhone() {
        return new BusinessException(HttpStatus.FORBIDDEN, "FORBIDDEN", "You can use only your own phone number",
                Map.of("phone", "Use the phone number you signed in with"));
    }
}
