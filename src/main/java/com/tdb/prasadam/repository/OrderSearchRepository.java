package com.tdb.prasadam.repository;

import com.tdb.prasadam.dto.request.OrderSearchRequest;
import com.tdb.prasadam.dto.response.OrderSummaryResponse;
import java.util.List;

public interface OrderSearchRepository {
    /** Returns the requested page, newest first, plus one extra row when another page follows. */
    List<OrderSummaryResponse> search(Long templeId, OrderSearchRequest request);
}
