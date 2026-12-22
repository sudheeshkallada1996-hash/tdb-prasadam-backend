package com.tdb.prasadam.service;

import com.tdb.prasadam.dto.request.CreateItemRequest;
import com.tdb.prasadam.dto.request.UpdateItemRequest;
import com.tdb.prasadam.dto.response.ItemResponse;
import java.util.List;

/** Manages the prasadam items a temple offers. */
public interface ItemService {
    ItemResponse create(Long templeId, CreateItemRequest request);

    List<ItemResponse> list(Long templeId);

    ItemResponse update(Long templeId, Long itemId, UpdateItemRequest request);

    /** Makes the item unlimited on every date that has no limit of its own. */
    ItemResponse removeDailyLimit(Long templeId, Long itemId);
}
