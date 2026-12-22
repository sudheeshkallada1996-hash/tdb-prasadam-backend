package com.tdb.prasadam.service;

import com.tdb.prasadam.dto.response.CollectionReportResponse;
import java.time.LocalDate;

/** Builds the reports that finance compares with the books. */
public interface CollectionReportService {
    /** Totals the orders placed on the date in India. Cancelled orders are not counted. */
    CollectionReportResponse daily(Long templeId, LocalDate date);
}
