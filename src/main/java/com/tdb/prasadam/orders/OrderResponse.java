package com.tdb.prasadam.orders;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record OrderResponse(Long id, Long templeId, String devoteeName, String phone, LocalDate collectionDate,
                            String counterCode, OrderStatus status, List<Line> lines, BigDecimal total,
                            Instant placedAt) {

    public record Line(Long itemId, String itemName, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {}

    static OrderResponse from(PrasadamOrder order) {
        var lines = order.getLines().stream()
                .map(line -> new Line(line.getItemId(), line.getItemName(), line.getUnitPrice(),
                        line.getQuantity(), line.getLineTotal()))
                .toList();
        return new OrderResponse(order.getId(), order.getTempleId(), order.getDevoteeName(), order.getPhone(),
                order.getCollectionDate(), order.getCounter().getCode(), order.getStatus(), lines,
                order.getTotal(), order.getCreatedAt());
    }
}
