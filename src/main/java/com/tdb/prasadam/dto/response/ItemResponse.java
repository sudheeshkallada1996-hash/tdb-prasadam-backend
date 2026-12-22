package com.tdb.prasadam.dto.response;

import java.math.BigDecimal;

/** A null dailyLimit means unlimited. */
public record ItemResponse(Long id, String name, BigDecimal price, Integer dailyLimit, boolean active) {}
