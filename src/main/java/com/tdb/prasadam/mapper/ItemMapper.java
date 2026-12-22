package com.tdb.prasadam.mapper;

import com.tdb.prasadam.dto.response.ItemResponse;
import com.tdb.prasadam.entity.Item;

public final class ItemMapper {
    private ItemMapper() {}

    public static ItemResponse toResponse(Item item) {
        return new ItemResponse(item.getId(), item.getName(), item.getPrice(), item.getDailyLimit(), item.isActive());
    }
}
