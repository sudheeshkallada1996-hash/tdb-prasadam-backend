package com.tdb.prasadam.service.impl;

import com.tdb.prasadam.dto.response.StockResponse;
import com.tdb.prasadam.exception.ConflictException;
import com.tdb.prasadam.exception.ResourceNotFoundException;
import com.tdb.prasadam.repository.DailyStockRepository;
import com.tdb.prasadam.repository.ItemRepository;
import com.tdb.prasadam.repository.TempleRepository;
import com.tdb.prasadam.service.InventoryService;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryServiceImpl implements InventoryService {
    private static final Logger log = LoggerFactory.getLogger(InventoryServiceImpl.class);
    private static final String DATE = "date";

    private final DailyStockRepository stock;
    private final ItemRepository items;
    private final TempleRepository temples;
    private final BookingWindow bookingWindow;

    public InventoryServiceImpl(DailyStockRepository stock, ItemRepository items, TempleRepository temples,
                                BookingWindow bookingWindow) {
        this.stock = stock;
        this.items = items;
        this.temples = temples;
        this.bookingWindow = bookingWindow;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Map<Long, Long> book(LocalDate date, Map<Long, Integer> quantities) {
        var shortages = new HashMap<Long, Long>();
        // Always lock in item order. Orders listing the same items differently would otherwise deadlock.
        new TreeMap<>(quantities).forEach((itemId, quantity) -> {
            if (!stock.book(itemId, date, quantity)) {
                shortages.put(itemId, stock.find(itemId, date).available());
            }
        });
        return shortages;
    }

    @Override
    @Transactional(readOnly = true)
    public List<StockResponse> list(Long templeId, LocalDate date) {
        if (!temples.existsById(templeId)) {
            throw new ResourceNotFoundException("Temple not found");
        }
        bookingWindow.requireViewable(date, DATE);
        List<StockResponse> rows = stock.findByTemple(templeId, date);
        log.debug("inventory listed temple={} date={} items={}", templeId, date, rows.size());
        return rows;
    }

    @Override
    @Transactional
    public StockResponse setLimit(Long templeId, Long itemId, LocalDate date, int limit) {
        requireItem(templeId, itemId);
        bookingWindow.requireOpen(date, DATE);
        if (!stock.setLimit(itemId, date, limit)) {
            log.info("limit refused, below booked item={} date={} limit={}", itemId, date, limit);
            throw new ConflictException("LIMIT_BELOW_BOOKED",
                    stock.find(itemId, date).booked() + " units are already booked for " + date);
        }
        log.info("daily limit set item={} temple={} date={} limit={}", itemId, templeId, date, limit);
        return stock.find(itemId, date);
    }

    @Override
    @Transactional
    public StockResponse removeLimit(Long templeId, Long itemId, LocalDate date) {
        requireItem(templeId, itemId);
        bookingWindow.requireOpen(date, DATE);
        stock.removeLimit(itemId, date);
        log.info("daily limit removed item={} temple={} date={}", itemId, templeId, date);
        return stock.find(itemId, date);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void release(LocalDate date, Map<Long, Integer> quantities) {
        // Same item order as booking, so a cancel and an order on the same items cannot deadlock.
        new TreeMap<>(quantities).forEach((itemId, quantity) -> stock.release(itemId, date, quantity));
    }

    private void requireItem(Long templeId, Long itemId) {
        if (items.findByIdAndTempleId(itemId, templeId).isEmpty()) {
            throw new ResourceNotFoundException("Item not found");
        }
    }
}
