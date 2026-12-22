package com.tdb.prasadam.repository;

import com.tdb.prasadam.entity.Temple;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TempleRepository extends JpaRepository<Temple, Long> {
    boolean existsByIdAndActiveTrue(Long id);

    List<Temple> findByActiveTrueOrderByName();
}
