package com.tdb.prasadam.dto.response;

import java.math.BigDecimal;

public record ItemResponse(Long id, String name, BigDecimal price, boolean active) {}
