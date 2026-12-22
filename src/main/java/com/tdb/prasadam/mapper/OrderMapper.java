package com.tdb.prasadam.mapper;

import com.tdb.prasadam.dto.response.OrderResponse;
import com.tdb.prasadam.entity.OrderLine;
import com.tdb.prasadam.entity.PrasadamOrder;

public final class OrderMapper {
    private OrderMapper() {}

    /** Reads the lazy counter and lines, so call it inside a transaction. */
    public static OrderResponse toResponse(PrasadamOrder order) {
        var lines = order.getLines().stream().map(OrderMapper::toLine).toList();
        return new OrderResponse(order.getId(), order.getTempleId(), order.getDevoteeName(), order.getPhone(),
                order.getCollectionDate(), order.getCounter().getCode(), order.getStatus(), lines,
                order.getTotal(), order.getCreatedAt());
    }

    private static OrderResponse.Line toLine(OrderLine line) {
        return new OrderResponse.Line(line.getItemId(), line.getItemName(), line.getUnitPrice(),
                line.getQuantity(), line.getLineTotal());
    }
}
