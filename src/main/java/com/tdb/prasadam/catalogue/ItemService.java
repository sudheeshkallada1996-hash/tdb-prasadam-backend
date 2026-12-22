package com.tdb.prasadam.catalogue;

import com.tdb.prasadam.exception.BusinessException;
import com.tdb.prasadam.exception.ConflictException;
import com.tdb.prasadam.exception.ResourceNotFoundException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ItemService {
    private final ItemRepository items;
    private final TempleRepository temples;

    public ItemService(ItemRepository items, TempleRepository temples) {
        this.items = items;
        this.temples = temples;
    }

    @Transactional
    public ItemResponse create(Long templeId, CreateItemRequest request) {
        requireTemple(templeId);
        String name = request.name().strip();
        requireUnusedName(templeId, name, null);
        boolean active = request.active() == null || request.active();
        return ItemResponse.from(items.saveAndFlush(new Item(templeId, name, request.price(), active)));
    }

    @Transactional(readOnly = true)
    public List<ItemResponse> list(Long templeId) {
        requireTemple(templeId);
        return items.findByTempleIdOrderById(templeId).stream().map(ItemResponse::from).toList();
    }

    @Transactional
    public ItemResponse update(Long templeId, Long itemId, UpdateItemRequest request) {
        if (request.name() == null && request.price() == null && request.active() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Provide a name, price or active flag to change");
        }
        Item item = items.findByIdAndTempleId(itemId, templeId)
                .orElseThrow(() -> new ResourceNotFoundException("Item not found"));
        if (request.name() != null) {
            String name = request.name().strip();
            requireUnusedName(templeId, name, itemId);
            item.rename(name);
        }
        if (request.price() != null) {
            item.changePrice(request.price());
        }
        if (request.active() != null) {
            item.setActive(request.active());
        }
        return ItemResponse.from(items.saveAndFlush(item));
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
