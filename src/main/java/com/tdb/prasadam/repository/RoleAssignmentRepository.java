package com.tdb.prasadam.repository;

import com.tdb.prasadam.dto.response.StaffResponse;
import com.tdb.prasadam.entity.RoleAssignment;
import com.tdb.prasadam.entity.StaffRole;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoleAssignmentRepository extends JpaRepository<RoleAssignment, Long> {
    List<RoleAssignment> findByAccountIdAndRevokedAtIsNull(Long accountId);

    List<RoleAssignment> findByAccountIdAndTempleIdAndRevokedAtIsNull(Long accountId, Long templeId);

    boolean existsByAccountIdAndTempleIdAndRoleAndRevokedAtIsNull(Long accountId, Long templeId, StaffRole role);

    Optional<RoleAssignment> findByAccountIdAndTempleIdAndRoleAndRevokedAtIsNull(Long accountId, Long templeId,
                                                                               StaffRole role);

    Optional<RoleAssignment> findByIdAndTempleIdAndRevokedAtIsNull(Long id, Long templeId);

    long countByTempleIdAndRoleAndRevokedAtIsNull(Long templeId, StaffRole role);

    @Query("""
            select new com.tdb.prasadam.dto.response.StaffResponse(r.id, a.phone, a.fullName, r.role)
            from RoleAssignment r join Account a on a.id = r.accountId
            where r.templeId = :templeId and r.revokedAt is null
            order by a.phone, r.id""")
    List<StaffResponse> findActiveStaff(@Param("templeId") Long templeId);
}
