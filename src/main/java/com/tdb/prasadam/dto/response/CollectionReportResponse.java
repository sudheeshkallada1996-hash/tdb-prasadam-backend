package com.tdb.prasadam.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Units and amount per item for orders placed on one day in India, cancelled orders left out. */
public record CollectionReportResponse(LocalDate date, List<Line> items, BigDecimal total) {

    public record Line(Long itemId, String itemName, long units, BigDecimal amount) {}
}
