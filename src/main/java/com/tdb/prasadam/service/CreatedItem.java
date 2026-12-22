package com.tdb.prasadam.service;

import com.tdb.prasadam.dto.response.ItemResponse;

/** The item, and whether it was an earlier one returned for a retried Idempotency-Key. */
public record CreatedItem(ItemResponse item, boolean replayed) {}
