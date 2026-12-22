package com.tdb.prasadam.dto.response;

import java.time.LocalDate;

/**
 * DailyLimit is the date's own limit, or the item's when the date has none.
 * Null dailyLimit and available mean unlimited.
 */
public record StockResponse(Long itemId, String itemName, boolean itemActive, LocalDate date,
                            Integer dailyLimit, long booked, Long available) {}
