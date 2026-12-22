package com.tdb.prasadam.catalogue;

import java.math.BigDecimal;

public record ItemResponse(Long id, String name, BigDecimal price, boolean active) {

    static ItemResponse from(Item item) {
        return new ItemResponse(item.getId(), item.getName(), item.getPrice(), item.isActive());
    }
}
