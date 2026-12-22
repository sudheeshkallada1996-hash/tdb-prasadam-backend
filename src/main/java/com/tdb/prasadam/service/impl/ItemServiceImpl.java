package com.tdb.prasadam.service.impl;

import com.tdb.prasadam.dto.request.CreateItemRequest;
import com.tdb.prasadam.dto.request.UpdateItemRequest;
import com.tdb.prasadam.dto.response.ItemResponse;
import com.tdb.prasadam.entity.Item;
import com.tdb.prasadam.exception.BusinessException;
import com.tdb.prasadam.exception.ConflictException;
import com.tdb.prasadam.exception.ResourceNotFoundException;
import com.tdb.prasadam.mapper.ItemMapper;
import com.tdb.prasadam.repository.IdempotencyLocks;
import com.tdb.prasadam.repository.ItemRepository;
import com.tdb.prasadam.repository.TempleRepository;
import com.tdb.prasadam.service.CreatedItem;
import com.tdb.prasadam.service.ItemService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ItemServiceImpl implements ItemService {
    private static final Logger log = LoggerFactory.getLogger(ItemServiceImpl.class);
    private static final Pattern IDEMPOTENCY_KEY = Pattern.compile("[A-Za-z0-9_-]{8,64}");

    private final ItemRepository items;
    private final TempleRepository temples;
    private final IdempotencyLocks locks;

    public ItemServiceImpl(ItemRepository items, TempleRepository temples, IdempotencyLocks locks) {
        this.items = items;
        this.temples = temples;
        this.locks = locks;
    }

    @Override
    @Transactional
    public CreatedItem create(Long templeId, String idempotencyKey, CreateItemRequest request) {
        if (idempotencyKey == null) {
            return new CreatedItem(ItemMapper.toResponse(save(templeId, request, null, null)), false);
        }
        requireKey(idempotencyKey);
        // Retries with the same key queue here. Once the first commits, they find its item below.
        locks.acquire(templeId + ":item:" + idempotencyKey);
        requireTemple(templeId);
        boolean active = !Boolean.FALSE.equals(request.active());
        String hash = fingerprint(request.name().strip(), request.price(), request.dailyLimit(), active);

        var earlier = items.findByTempleIdAndClientKey(templeId, idempotencyKey);
        if (earlier.isPresent()) {
            if (!earlier.get().getRequestHash().equals(hash)) {
                throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY, "IDEMPOTENCY_KEY_REUSED",
                        "This key was already used for a different item",
                        Map.of("Idempotency-Key", "Use a new key for a different item"));
            }
            log.info("item replayed id={} temple={}", earlier.get().getId(), templeId);
            return new CreatedItem(ItemMapper.toResponse(earlier.get()), true);
        }
        return new CreatedItem(ItemMapper.toResponse(save(templeId, request, idempotencyKey, hash)), false);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ItemResponse> list(Long templeId) {
        requireTemple(templeId);
        List<ItemResponse> all = items.findByTempleIdOrderById(templeId).stream().map(ItemMapper::toResponse).toList();
        log.debug("items listed temple={} count={}", templeId, all.size());
        return all;
    }

    @Override
    @Transactional
    public ItemResponse update(Long templeId, Long itemId, UpdateItemRequest request) {
        if (request.name() == null && request.price() == null
                && request.dailyLimit() == null && request.active() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Provide a name, price, daily limit or active flag to change");
        }
        Item item = findItem(templeId, itemId);
        if (request.name() != null) {
            String name = request.name().strip();
            requireUnusedName(templeId, name, itemId);
            item.rename(name);
        }
        if (request.price() != null) {
            item.changePrice(request.price());
        }
        if (request.dailyLimit() != null) {
            item.setDailyLimit(request.dailyLimit());
        }
        if (request.active() != null) {
            item.setActive(request.active());
        }
        ItemResponse updated = ItemMapper.toResponse(items.saveAndFlush(item));
        log.info("item updated id={} temple={}", itemId, templeId);
        return updated;
    }

    @Override
    @Transactional
    public ItemResponse removeDailyLimit(Long templeId, Long itemId) {
        Item item = findItem(templeId, itemId);
        item.setDailyLimit(null);
        log.info("item daily limit removed id={} temple={}", itemId, templeId);
        return ItemMapper.toResponse(items.saveAndFlush(item));
    }

    private Item save(Long templeId, CreateItemRequest request, String clientKey, String hash) {
        requireTemple(templeId);
        String name = request.name().strip();
        requireUnusedName(templeId, name, null);
        boolean active = !Boolean.FALSE.equals(request.active());
        Item saved = items.saveAndFlush(new Item(templeId, name, request.price(), request.dailyLimit(), active,
                clientKey, hash));
        log.info("item created id={} temple={} active={} keyed={}", saved.getId(), templeId, active, clientKey != null);
        return saved;
    }

    private Item findItem(Long templeId, Long itemId) {
        return items.findByIdAndTempleId(itemId, templeId)
                .orElseThrow(() -> new ResourceNotFoundException("Item not found"));
    }

    private void requireTemple(Long templeId) {
        if (!temples.existsById(templeId)) {
            throw new ResourceNotFoundException("Temple not found");
        }
    }

    // Gives a clear message. The unique index still decides between simultaneous requests.
    private void requireUnusedName(Long templeId, String name, Long ownId) {
        items.findByTempleIdAndNameIgnoreCase(templeId, name)
                .filter(existing -> !existing.getId().equals(ownId))
                .ifPresent(existing -> {
                    throw new ConflictException("ITEM_EXISTS", "This temple already has an item with that name");
                });
    }

    private static void requireKey(String key) {
        if (!IDEMPOTENCY_KEY.matcher(key).matches()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid request",
                    Map.of("Idempotency-Key", "Send a unique key of 8 to 64 letters, digits, '-' or '_'"));
        }
    }

    /** A hash of what the create request says. The name is length-prefixed so separators cannot collide. */
    private static String fingerprint(String name, BigDecimal price, Integer dailyLimit, boolean active) {
        String canonical = name.length() + ":" + name + "|" + price.setScale(2).toPlainString()
                + "|" + (dailyLimit == null ? "-" : dailyLimit) + "|" + active;
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
