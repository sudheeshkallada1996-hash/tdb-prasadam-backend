package com.tdb.prasadam.service;

import com.tdb.prasadam.dto.request.PlaceOrderRequest;
import com.tdb.prasadam.dto.response.OrderResponse;

/** Places and reads pre-orders. */
public interface OrderService {
    /** Books stock and saves the order together, or changes nothing. */
    OrderResponse place(Long templeId, PlaceOrderRequest request);

    OrderResponse get(Long templeId, Long orderId);
}
