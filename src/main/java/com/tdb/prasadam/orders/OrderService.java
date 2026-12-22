package com.tdb.prasadam.orders;

import com.tdb.prasadam.catalogue.Counter;
import com.tdb.prasadam.catalogue.CounterRepository;
import com.tdb.prasadam.catalogue.Item;
import com.tdb.prasadam.catalogue.ItemRepository;
import com.tdb.prasadam.catalogue.TempleRepository;
import com.tdb.prasadam.exception.BusinessException;
import com.tdb.prasadam.exception.ResourceNotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {
    private final OrderRepository orders;
    private final ItemRepository items;
    private final CounterRepository counters;
    private final TempleRepository temples;
    private final Clock businessClock;

    public OrderService(OrderRepository orders, ItemRepository items, CounterRepository counters,
                        TempleRepository temples, Clock businessClock) {
        this.orders = orders;
        this.items = items;
        this.counters = counters;
        this.temples = temples;
        this.businessClock = businessClock;
    }

    @Transactional
    public OrderResponse place(Long templeId, PlaceOrderRequest request) {
        if (!temples.existsByIdAndActiveTrue(templeId)) {
            throw new ResourceNotFoundException("Temple not found");
        }
        requireCollectionDate(request.collectionDate());
        Counter counter = counters.findByTempleIdAndCodeAndActiveTrue(
                        templeId, request.counterCode().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "COUNTER_NOT_AVAILABLE",
                        "The collection counter is not available",
                        Map.of("counterCode", "No active counter with this code at this temple")));
        Map<Long, Item> available = requireItems(templeId, request.lines());

        var order = new PrasadamOrder(templeId, counter, request.devoteeName().strip(),
                normalisePhone(request.phone()), request.collectionDate());
        var quantities = new LinkedHashMap<Long, Integer>();
        request.lines().forEach(line -> quantities.merge(line.itemId(), line.quantity(), Integer::sum));
        quantities.forEach((itemId, quantity) -> order.addLine(available.get(itemId), quantity));
        return OrderResponse.from(orders.saveAndFlush(order));
    }

    @Transactional(readOnly = true)
    public OrderResponse get(Long templeId, Long orderId) {
        return orders.findByIdAndTempleId(orderId, templeId).map(OrderResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
    }

    private void requireCollectionDate(LocalDate date) {
        LocalDate today = LocalDate.now(businessClock);
        String error = date.isBefore(today) ? "Collection date must be today or later"
                : date.isAfter(today.plusYears(1)) ? "Collection date must be within one year" : null;
        if (error != null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid request",
                    Map.of("collectionDate", error));
        }
    }

    /** Reports every unusable line at once, before anything is saved. */
    private Map<Long, Item> requireItems(Long templeId, List<PlaceOrderRequest.Line> lines) {
        var ids = lines.stream().map(PlaceOrderRequest.Line::itemId).distinct().toList();
        Map<Long, Item> found = items.findByTempleIdAndIdIn(templeId, ids).stream()
                .collect(Collectors.toMap(Item::getId, Function.identity()));
        var errors = new LinkedHashMap<String, String>();
        for (int i = 0; i < lines.size(); i++) {
            Item item = found.get(lines.get(i).itemId());
            if (item == null) {
                errors.put("lines[" + i + "].itemId", "Item not found at this temple");
            } else if (!item.isActive()) {
                errors.put("lines[" + i + "].itemId", item.getName() + " is not available");
            }
        }
        if (!errors.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "ITEM_NOT_AVAILABLE",
                    "One or more items are not available", errors);
        }
        return found;
    }

    // The request pattern guarantees a 10-digit number after any country or trunk prefix.
    private static String normalisePhone(String phone) {
        String digits = phone.replaceAll("\\D", "");
        return "+91" + digits.substring(digits.length() - 10);
    }
}
