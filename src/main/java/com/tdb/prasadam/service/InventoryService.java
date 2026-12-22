package com.tdb.prasadam.service;

import com.tdb.prasadam.dto.response.StockResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Tracks the daily limit and booked units of each item per collection date. */
public interface InventoryService {
    /**
     * Books every item for one collection date inside the caller's transaction.
     * Returns the units left for each item that did not fit. The caller must then throw,
     * which rolls back the items that did.
     */
    Map<Long, Long> book(LocalDate date, Map<Long, Integer> quantities);

    List<StockResponse> list(Long templeId, LocalDate date);

    StockResponse setLimit(Long templeId, Long itemId, LocalDate date, int limit);

    StockResponse removeLimit(Long templeId, Long itemId, LocalDate date);

    /** Gives back the units of a cancelled order for one collection date, inside the caller's transaction. */
    void release(LocalDate date, Map<Long, Integer> quantities);
}
