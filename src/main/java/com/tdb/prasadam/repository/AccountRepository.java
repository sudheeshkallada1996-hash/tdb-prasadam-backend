package com.tdb.prasadam.repository;

import com.tdb.prasadam.entity.Account;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountRepository extends JpaRepository<Account, Long> {
    Optional<Account> findByPhone(String phone);

    /** Safe when two requests create the same phone at once: one inserts and both then find it. Returns 1 if new. */
    @Modifying
    @Query(value = """
            insert into accounts (phone, created_at, updated_at, created_by, updated_by)
            values (:phone, now(), now(), :by, :by)
            on conflict (phone) do nothing""", nativeQuery = true)
    int insertIfMissing(@Param("phone") String phone, @Param("by") String createdBy);
}
