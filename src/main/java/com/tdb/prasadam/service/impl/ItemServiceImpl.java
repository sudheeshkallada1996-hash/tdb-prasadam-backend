package com.tdb.prasadam.service.impl;

import com.tdb.prasadam.dto.request.CreateItemRequest;
import com.tdb.prasadam.dto.request.UpdateItemRequest;
import com.tdb.prasadam.dto.response.ItemResponse;
import com.tdb.prasadam.entity.Item;
import com.tdb.prasadam.exception.BusinessException;
import com.tdb.prasadam.exception.ConflictException;
import com.tdb.prasadam.exception.ResourceNotFoundException;
import com.tdb.prasadam.mapper.ItemMapper;
import com.tdb.prasadam.repository.ItemRepository;
import com.tdb.prasadam.repository.TempleRepository;
import com.tdb.prasadam.service.ItemService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ItemServiceImpl implements ItemService {
    private final ItemRepository items;
    private final TempleRepository temples;

    public ItemServiceImpl(ItemRepository items, TempleRepository temples) {
        this.items = items;
        this.temples = temples;
    }

    @Override
    @Transactional
    public ItemResponse create(Long templeId, CreateItemRequest request) {
        requireTemple(templeId);
        String name = request.name().strip();
        requireUnusedName(templeId, name, null);
        boolean active = !Boolean.FALSE.equals(request.active());
        var item = new Item(templeId, name, request.price(), request.dailyLimit(), active);
        return ItemMapper.toResponse(items.saveAndFlush(item));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ItemResponse> list(Long templeId) {
        requireTemple(templeId);
        return items.findByTempleIdOrderById(templeId).stream().map(ItemMapper::toResponse).toList();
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
        return ItemMapper.toResponse(items.saveAndFlush(item));
    }

    @Override
    @Transactional
    public ItemResponse removeDailyLimit(Long templeId, Long itemId) {
        Item item = findItem(templeId, itemId);
        item.setDailyLimit(null);
        return ItemMapper.toResponse(items.saveAndFlush(item));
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
}
