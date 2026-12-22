package com.tdb.prasadam.service;

import com.tdb.prasadam.dto.request.OrderSearchRequest;
import com.tdb.prasadam.dto.request.PlaceOrderRequest;
import com.tdb.prasadam.dto.response.OrderResponse;
import com.tdb.prasadam.dto.response.OrderSummaryResponse;
import com.tdb.prasadam.dto.response.PageResponse;

/** Places and reads pre-orders. */
public interface OrderService {
    /**
     * Books stock and saves the order together, or changes nothing.
     * A retry with the same key and the same request returns the first order and books nothing new.
     */
    PlacedOrder place(Long templeId, String idempotencyKey, PlaceOrderRequest request);

    /** Cancels a confirmed order and gives back its stock. Cancelling a cancelled order changes nothing. */
    OrderResponse cancel(Long templeId, Long orderId);

    OrderResponse get(Long templeId, Long orderId);

    /** Lists a temple's orders, newest first. */
    PageResponse<OrderSummaryResponse> search(Long templeId, OrderSearchRequest request);
}
