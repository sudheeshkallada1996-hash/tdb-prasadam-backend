package com.tdb.prasadam.service.impl;

import com.tdb.prasadam.dto.request.OrderSearchRequest;
import com.tdb.prasadam.dto.request.PlaceOrderRequest;
import com.tdb.prasadam.dto.response.OrderResponse;
import com.tdb.prasadam.dto.response.OrderSummaryResponse;
import com.tdb.prasadam.dto.response.PageResponse;
import com.tdb.prasadam.entity.Counter;
import com.tdb.prasadam.entity.Item;
import com.tdb.prasadam.entity.OrderStatus;
import com.tdb.prasadam.entity.PrasadamOrder;
import com.tdb.prasadam.exception.BusinessException;
import com.tdb.prasadam.exception.ConflictException;
import com.tdb.prasadam.exception.ResourceNotFoundException;
import com.tdb.prasadam.mapper.OrderMapper;
import com.tdb.prasadam.repository.CounterRepository;
import com.tdb.prasadam.repository.ItemRepository;
import com.tdb.prasadam.repository.OrderRepository;
import com.tdb.prasadam.repository.TempleRepository;
import com.tdb.prasadam.service.InventoryService;
import com.tdb.prasadam.service.OrderService;
import com.tdb.prasadam.util.PhoneNumbers;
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
public class OrderServiceImpl implements OrderService {
    private final OrderRepository orders;
    private final ItemRepository items;
    private final CounterRepository counters;
    private final TempleRepository temples;
    private final InventoryService inventory;
    private final BookingWindow bookingWindow;

    public OrderServiceImpl(OrderRepository orders, ItemRepository items, CounterRepository counters,
                            TempleRepository temples, InventoryService inventory, BookingWindow bookingWindow) {
        this.orders = orders;
        this.items = items;
        this.counters = counters;
        this.temples = temples;
        this.inventory = inventory;
        this.bookingWindow = bookingWindow;
    }

    @Override
    @Transactional
    public OrderResponse place(Long templeId, PlaceOrderRequest request) {
        if (!temples.existsByIdAndActiveTrue(templeId)) {
            throw new ResourceNotFoundException("Temple not found");
        }
        bookingWindow.requireOpen(request.collectionDate(), "collectionDate");
        Counter counter = counters.findByTempleIdAndCodeAndActiveTrue(
                        templeId, request.counterCode().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "COUNTER_NOT_AVAILABLE",
                        "The collection counter is not available",
                        Map.of("counterCode", "No active counter with this code at this temple")));
        Map<Long, Item> available = requireItems(templeId, request.lines());

        var order = new PrasadamOrder(templeId, counter, request.devoteeName().strip(),
                PhoneNumbers.normalise(request.phone()), request.collectionDate());
        var quantities = new LinkedHashMap<Long, Integer>();
        request.lines().forEach(line -> quantities.merge(line.itemId(), line.quantity(), Integer::sum));
        bookStock(request, quantities);
        quantities.forEach((itemId, quantity) -> order.addLine(available.get(itemId), quantity));
        return OrderMapper.toResponse(orders.saveAndFlush(order));
    }

    @Override
    @Transactional
    public OrderResponse cancel(Long templeId, Long orderId) {
        // The row lock makes two cancels of one order wait, so the second sees CANCELLED and releases nothing.
        PrasadamOrder order = orders.findForUpdate(orderId, templeId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        if (order.getStatus() == OrderStatus.CANCELLED) {
            return OrderMapper.toResponse(order);
        }
        if (order.getStatus() == OrderStatus.COLLECTED) {
            throw new ConflictException("ORDER_NOT_CANCELLABLE", "A collected order cannot be cancelled");
        }
        var quantities = new LinkedHashMap<Long, Integer>();
        order.getLines().forEach(line -> quantities.merge(line.getItemId(), line.getQuantity(), Integer::sum));
        inventory.release(order.getCollectionDate(), quantities);
        order.cancel();
        return OrderMapper.toResponse(orders.saveAndFlush(order));
    }

    @Override
    @Transactional(readOnly = true)
    public OrderResponse get(Long templeId, Long orderId) {
        return orders.findByIdAndTempleId(orderId, templeId).map(OrderMapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<OrderSummaryResponse> search(Long templeId, OrderSearchRequest request) {
        if (!temples.existsById(templeId)) {
            throw new ResourceNotFoundException("Temple not found");
        }
        if (request.page() != null && request.beforeId() != null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid request",
                    Map.of("beforeId", "Use either page or beforeId"));
        }
        if (request.collectionDate() != null) {
            bookingWindow.requireViewable(request.collectionDate(), "collectionDate");
        }
        List<OrderSummaryResponse> found = orders.search(templeId, request);
        boolean hasNext = found.size() > request.size();
        List<OrderSummaryResponse> page = hasNext ? found.subList(0, request.size()) : found;
        Long nextBeforeId = hasNext ? page.get(page.size() - 1).id() : null;
        return new PageResponse<>(page, request.page(), request.size(), hasNext, nextBeforeId);
    }

    /** Books stock for the collection date. Throwing rolls back the whole order. */
    private void bookStock(PlaceOrderRequest request, Map<Long, Integer> quantities) {
        Map<Long, Long> shortages = inventory.book(request.collectionDate(), quantities);
        if (shortages.isEmpty()) {
            return;
        }
        var errors = new LinkedHashMap<String, String>();
        for (int i = 0; i < request.lines().size(); i++) {
            Long left = shortages.get(request.lines().get(i).itemId());
            if (left != null) {
                errors.put(lineField(i, "quantity"), left == 0
                        ? "Sold out for " + request.collectionDate()
                        : "Only " + left + " left for " + request.collectionDate());
            }
        }
        throw new BusinessException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                "Not enough stock for the collection date", errors);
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
                errors.put(lineField(i, "itemId"), "Item not found at this temple");
            } else if (!item.isActive()) {
                errors.put(lineField(i, "itemId"), item.getName() + " is not available");
            }
        }
        if (!errors.isEmpty()) {
            throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "ITEM_NOT_AVAILABLE",
                    "One or more items are not available", errors);
        }
        return found;
    }

    private static String lineField(int index, String name) {
        return "lines[" + index + "]." + name;
    }
}
