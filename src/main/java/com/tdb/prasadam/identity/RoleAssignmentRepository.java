package com.tdb.prasadam.identity;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleAssignmentRepository extends JpaRepository<RoleAssignment, Long> {
    List<RoleAssignment> findByAccountIdAndRevokedAtIsNull(Long accountId);

    boolean existsByAccountIdAndTempleIdAndRoleAndRevokedAtIsNull(Long accountId, Long templeId, StaffRole role);
}
