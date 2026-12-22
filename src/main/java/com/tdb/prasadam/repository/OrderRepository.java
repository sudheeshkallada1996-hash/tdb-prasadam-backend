package com.tdb.prasadam.repository;

import com.tdb.prasadam.entity.PrasadamOrder;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<PrasadamOrder, Long>, OrderSearchRepository {
    Optional<PrasadamOrder> findByIdAndTempleId(Long id, Long templeId);
}
