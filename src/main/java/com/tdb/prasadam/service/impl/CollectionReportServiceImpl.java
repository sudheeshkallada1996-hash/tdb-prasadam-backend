package com.tdb.prasadam.service.impl;

import com.tdb.prasadam.dto.response.CollectionReportResponse;
import com.tdb.prasadam.exception.ResourceNotFoundException;
import com.tdb.prasadam.repository.CollectionReportRepository;
import com.tdb.prasadam.repository.TempleRepository;
import com.tdb.prasadam.service.CollectionReportService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CollectionReportServiceImpl implements CollectionReportService {
    private static final Logger log = LoggerFactory.getLogger(CollectionReportServiceImpl.class);
    private final CollectionReportRepository reports;
    private final TempleRepository temples;
    private final BookingWindow bookingWindow;
    private final ZoneId zone;

    public CollectionReportServiceImpl(CollectionReportRepository reports, TempleRepository temples,
                                       BookingWindow bookingWindow, Clock businessClock) {
        this.reports = reports;
        this.temples = temples;
        this.bookingWindow = bookingWindow;
        this.zone = businessClock.getZone();
    }

    @Override
    @Transactional(readOnly = true)
    public CollectionReportResponse daily(Long templeId, LocalDate date) {
        if (!temples.existsById(templeId)) {
            throw new ResourceNotFoundException("Temple not found");
        }
        bookingWindow.requireViewable(date, "date");
        // A day runs from midnight India time to the next midnight, so 00:15 counts on that date.
        Instant from = date.atStartOfDay(zone).toInstant();
        Instant to = date.plusDays(1).atStartOfDay(zone).toInstant();
        var items = reports.itemTotals(templeId, from, to);
        // Summed from the same paisa values as each line, so the total always matches the items.
        BigDecimal total = items.stream().map(CollectionReportResponse.Line::amount)
                .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
        log.info("collection report temple={} date={} items={} total={}", templeId, date, items.size(), total);
        return new CollectionReportResponse(date, items, total);
    }
}
