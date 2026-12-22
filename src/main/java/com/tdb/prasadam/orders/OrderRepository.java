package com.tdb.prasadam.orders;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<PrasadamOrder, Long> {
    Optional<PrasadamOrder> findByIdAndTempleId(Long id, Long templeId);
}
