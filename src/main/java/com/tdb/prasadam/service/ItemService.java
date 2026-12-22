package com.tdb.prasadam.service;

import com.tdb.prasadam.dto.request.CreateItemRequest;
import com.tdb.prasadam.dto.request.UpdateItemRequest;
import com.tdb.prasadam.dto.response.ItemResponse;
import java.util.List;

/** Manages the prasadam items a temple offers. */
public interface ItemService {
    /** Creates an item. With an Idempotency-Key, a retry returns the first item instead of failing. */
    CreatedItem create(Long templeId, String idempotencyKey, CreateItemRequest request);

    List<ItemResponse> list(Long templeId);

    ItemResponse update(Long templeId, Long itemId, UpdateItemRequest request);

    /** Makes the item unlimited on every date that has no limit of its own. */
    ItemResponse removeDailyLimit(Long templeId, Long itemId);
}
