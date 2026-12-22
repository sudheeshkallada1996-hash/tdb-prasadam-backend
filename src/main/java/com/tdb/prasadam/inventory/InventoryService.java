package com.tdb.prasadam.inventory;

import com.tdb.prasadam.catalogue.ItemRepository;
import com.tdb.prasadam.catalogue.TempleRepository;
import com.tdb.prasadam.exception.ConflictException;
import com.tdb.prasadam.exception.ResourceNotFoundException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventoryService {
    private final DailyStockRepository stock;
    private final ItemRepository items;
    private final TempleRepository temples;
    private final BookingWindow bookingWindow;

    InventoryService(DailyStockRepository stock, ItemRepository items, TempleRepository temples,
                     BookingWindow bookingWindow) {
        this.stock = stock;
        this.items = items;
        this.temples = temples;
        this.bookingWindow = bookingWindow;
    }

    /**
     * Books every item for one collection date inside the caller's transaction.
     * Returns the units left for each item that did not fit. The caller must then throw,
     * which rolls back the items that did.
     */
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

    @Transactional(readOnly = true)
    public List<StockResponse> list(Long templeId, LocalDate date) {
        if (!temples.existsById(templeId)) {
            throw new ResourceNotFoundException("Temple not found");
        }
        bookingWindow.requireViewable(date, "date");
        return stock.findByTemple(templeId, date);
    }

    @Transactional
    public StockResponse setLimit(Long templeId, Long itemId, LocalDate date, int limit) {
        requireItem(templeId, itemId);
        bookingWindow.requireOpen(date, "date");
        if (!stock.setLimit(itemId, date, limit)) {
            throw new ConflictException("LIMIT_BELOW_BOOKED",
                    stock.find(itemId, date).booked() + " units are already booked for " + date);
        }
        return stock.find(itemId, date);
    }

    @Transactional
    public StockResponse removeLimit(Long templeId, Long itemId, LocalDate date) {
        requireItem(templeId, itemId);
        bookingWindow.requireOpen(date, "date");
        stock.removeLimit(itemId, date);
        return stock.find(itemId, date);
    }

    private void requireItem(Long templeId, Long itemId) {
        if (items.findByIdAndTempleId(itemId, templeId).isEmpty()) {
            throw new ResourceNotFoundException("Item not found");
        }
    }
}
