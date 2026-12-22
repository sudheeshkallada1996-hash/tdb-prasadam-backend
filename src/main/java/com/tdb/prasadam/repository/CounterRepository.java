package com.tdb.prasadam.repository;

import com.tdb.prasadam.entity.Counter;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CounterRepository extends JpaRepository<Counter, Long> {
    Optional<Counter> findByTempleIdAndCodeAndActiveTrue(Long templeId, String code);

    List<Counter> findByTempleIdAndActiveTrueOrderByName(Long templeId);
}
