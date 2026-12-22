package com.tdb.prasadam.dto.response;

import com.tdb.prasadam.entity.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record OrderResponse(Long id, Long templeId, String devoteeName, String phone, LocalDate collectionDate,
                            String counterCode, OrderStatus status, List<Line> lines, BigDecimal total,
                            Instant placedAt) {

    public record Line(Long itemId, String itemName, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {}
}
