package com.tdb.prasadam.repository;

import com.tdb.prasadam.entity.Item;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ItemRepository extends JpaRepository<Item, Long> {
    List<Item> findByTempleIdOrderById(Long templeId);

    Optional<Item> findByIdAndTempleId(Long id, Long templeId);

    List<Item> findByTempleIdAndIdIn(Long templeId, Collection<Long> ids);

    Optional<Item> findByTempleIdAndNameIgnoreCase(Long templeId, String name);

    Optional<Item> findByTempleIdAndClientKey(Long templeId, String clientKey);
}
