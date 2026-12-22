package com.tdb.prasadam.repository;

import com.tdb.prasadam.entity.PrasadamOrder;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<PrasadamOrder, Long>, OrderSearchRepository {
    Optional<PrasadamOrder> findByIdAndTempleId(Long id, Long templeId);

    Optional<PrasadamOrder> findByTempleIdAndClientKey(Long templeId, String clientKey);

    /** Locks the order row until the transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from PrasadamOrder o where o.id = :id and o.templeId = :templeId")
    Optional<PrasadamOrder> findForUpdate(@Param("id") Long id, @Param("templeId") Long templeId);
}
