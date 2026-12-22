package com.tdb.prasadam.repository;

import com.tdb.prasadam.entity.RoleAssignment;
import com.tdb.prasadam.entity.StaffRole;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleAssignmentRepository extends JpaRepository<RoleAssignment, Long> {
    List<RoleAssignment> findByAccountIdAndRevokedAtIsNull(Long accountId);

    boolean existsByAccountIdAndTempleIdAndRoleAndRevokedAtIsNull(Long accountId, Long templeId, StaffRole role);
}
