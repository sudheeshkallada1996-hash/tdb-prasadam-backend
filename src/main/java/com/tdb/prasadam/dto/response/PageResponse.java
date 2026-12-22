package com.tdb.prasadam.dto.response;

import java.util.List;

/**
 * There is no total count, because counting would read every matching row on each request.
 * Page is null when the request used beforeId. NextBeforeId is null on the last page.
 */
public record PageResponse<T>(List<T> items, Integer page, int size, boolean hasNext, Long nextBeforeId) {}
