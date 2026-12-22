package com.tdb.prasadam.service;

import com.tdb.prasadam.dto.response.OrderResponse;

/** An order, and whether it was an earlier order returned again for a retried request. */
public record PlacedOrder(OrderResponse order, boolean replayed) {}
