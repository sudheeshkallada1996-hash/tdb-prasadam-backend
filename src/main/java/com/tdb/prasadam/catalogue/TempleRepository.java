package com.tdb.prasadam.catalogue;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TempleRepository extends JpaRepository<Temple, Long> {
    boolean existsByIdAndActiveTrue(Long id);
}
