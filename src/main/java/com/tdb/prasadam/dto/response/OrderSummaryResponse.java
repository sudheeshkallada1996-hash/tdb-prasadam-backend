package com.tdb.prasadam.dto.response;

import com.tdb.prasadam.entity.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** One search result. The order itself has the lines. */
public record OrderSummaryResponse(Long id, String devoteeName, String phone, LocalDate collectionDate,
                                   String counterCode, OrderStatus status, BigDecimal total, Instant placedAt) {}
