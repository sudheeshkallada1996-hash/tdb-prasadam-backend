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
import com.tdb.prasadam.repository.IdempotencyLocks;
import com.tdb.prasadam.repository.ItemRepository;
import com.tdb.prasadam.repository.OrderRepository;
import com.tdb.prasadam.repository.TempleRepository;
import com.tdb.prasadam.service.InventoryService;
import com.tdb.prasadam.service.PlacedOrder;
import com.tdb.prasadam.service.OrderService;
import com.tdb.prasadam.util.PhoneNumbers;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderServiceImpl implements OrderService {
    private static final Logger log = LoggerFactory.getLogger(OrderServiceImpl.class);
    private static final Pattern IDEMPOTENCY_KEY = Pattern.compile("[A-Za-z0-9_-]{8,64}");

    private final OrderRepository orders;
    private final ItemRepository items;
    private final CounterRepository counters;
    private final TempleRepository temples;
    private final InventoryService inventory;
    private final BookingWindow bookingWindow;
    private final IdempotencyLocks locks;
    private final ZoneId zone;

    public OrderServiceImpl(OrderRepository orders, ItemRepository items, CounterRepository counters,
                            TempleRepository temples, InventoryService inventory, BookingWindow bookingWindow,
                            IdempotencyLocks locks, Clock businessClock) {
        this.orders = orders;
        this.items = items;
        this.counters = counters;
        this.temples = temples;
        this.inventory = inventory;
        this.bookingWindow = bookingWindow;
        this.locks = locks;
        this.zone = businessClock.getZone();
    }

    @Override
    @Transactional
    public PlacedOrder place(Long templeId, String idempotencyKey, PlaceOrderRequest request) {
        requireIdempotencyKey(idempotencyKey);
        // Retries with the same key queue here. Once the first commits, they find its order below.
        locks.acquire(templeId + ":" + idempotencyKey);
        if (!temples.existsByIdAndActiveTrue(templeId)) {
            throw new ResourceNotFoundException("Temple not found");
        }
        String name = request.devoteeName().strip();
        String phone = PhoneNumbers.normalise(request.phone());
        String counterCode = request.counterCode().toUpperCase(Locale.ROOT);
        var quantities = new LinkedHashMap<Long, Integer>();
        request.lines().forEach(line -> quantities.merge(line.itemId(), line.quantity(), Integer::sum));
        String fingerprint = fingerprint(name, phone, request.collectionDate(), counterCode, quantities);

        var earlier = orders.findByTempleIdAndClientKey(templeId, idempotencyKey);
        if (earlier.isPresent()) {
            if (!earlier.get().getRequestHash().equals(fingerprint)) {
                log.warn("idempotency key reused temple={}", templeId);
                throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "IDEMPOTENCY_KEY_REUSED",
                        "This key was already used for a different order",
                        Map.of("Idempotency-Key", "Use a new key for a different order"));
            }
            OrderResponse replay = OrderMapper.toResponse(earlier.get());
            log.info("order replayed id={} temple={}", replay.id(), templeId);
            return new PlacedOrder(replay, true);
        }

        bookingWindow.requireOpen(request.collectionDate(), "collectionDate");
        Counter counter = counters.findByTempleIdAndCodeAndActiveTrue(templeId, counterCode)
                .orElseThrow(() -> new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "COUNTER_NOT_AVAILABLE",
                        "The collection counter is not available",
                        Map.of("counterCode", "No active counter with this code at this temple")));
        Map<Long, Item> available = requireItems(templeId, request.lines());

        var order = new PrasadamOrder(templeId, counter, name, phone, request.collectionDate(),
                idempotencyKey, fingerprint);
        bookStock(request, quantities);
        quantities.forEach((itemId, quantity) -> order.addLine(available.get(itemId), quantity));
        OrderResponse saved = OrderMapper.toResponse(orders.saveAndFlush(order));
        log.info("order placed id={} temple={} counter={} date={} items={} total={}",
                saved.id(), templeId, counterCode, request.collectionDate(), quantities.size(), saved.total());
        return new PlacedOrder(saved, false);
    }

    @Override
    @Transactional
    public OrderResponse cancel(Long templeId, Long orderId) {
        // The row lock makes two cancels of one order wait, so the second sees CANCELLED and releases nothing.
        PrasadamOrder order = orders.findForUpdate(orderId, templeId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        if (order.getStatus() == OrderStatus.CANCELLED) {
            log.info("cancel repeated, nothing changed id={} temple={}", orderId, templeId);
            return OrderMapper.toResponse(order);
        }
        if (order.getStatus() == OrderStatus.COLLECTED) {
            throw new ConflictException("ORDER_NOT_CANCELLABLE", "A collected order cannot be cancelled");
        }
        // A closed day's totals must not change after the fact.
        if (order.getCollectionDate().isBefore(LocalDate.now(zone))) {
            throw new ConflictException("ORDER_DATE_PASSED", "A pre-order for a past collection date cannot be cancelled");
        }
        var quantities = new LinkedHashMap<Long, Integer>();
        order.getLines().forEach(line -> quantities.merge(line.getItemId(), line.getQuantity(), Integer::sum));
        inventory.release(order.getCollectionDate(), quantities);
        order.cancel();
        OrderResponse cancelled = OrderMapper.toResponse(orders.saveAndFlush(order));
        log.info("order cancelled id={} temple={} date={}", cancelled.id(), templeId, order.getCollectionDate());
        return cancelled;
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
        log.debug("order search temple={} returned={} hasNext={}", templeId, page.size(), hasNext);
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
        log.info("insufficient stock date={} shortages={}", request.collectionDate(), shortages);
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

    private static void requireIdempotencyKey(String key) {
        if (key == null || !IDEMPOTENCY_KEY.matcher(key).matches()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid request",
                    Map.of("Idempotency-Key", "Send a unique key of 8 to 64 letters, digits, '-' or '_'"));
        }
    }

    /** A hash of what the order says, so a reused key with a different order can be told apart. */
    private static String fingerprint(String name, String phone, LocalDate date, String counterCode,
                                      Map<Long, Integer> quantities) {
        var canonical = new StringBuilder(name).append('|').append(phone).append('|').append(date)
                .append('|').append(counterCode).append('|');
        new TreeMap<>(quantities).forEach((itemId, quantity) ->
                canonical.append(itemId).append(':').append(quantity).append(';'));
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private static String lineField(int index, String name) {
        return "lines[" + index + "]." + name;
    }
}
