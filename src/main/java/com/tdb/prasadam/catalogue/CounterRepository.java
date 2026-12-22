package com.tdb.prasadam.catalogue;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CounterRepository extends JpaRepository<Counter, Long> {
    Optional<Counter> findByTempleIdAndCodeAndActiveTrue(Long templeId, String code);
}
