package com.tdb.prasadam.identity;

import com.tdb.prasadam.entity.VersionedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "role_assignments")
public class RoleAssignment extends VersionedEntity {

    @Column(name = "account_id", nullable = false, updatable = false)
    private Long accountId;

    @Column(name = "temple_id", nullable = false, updatable = false)
    private Long templeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 32)
    private StaffRole role;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected RoleAssignment() {}

    public RoleAssignment(Long accountId, Long templeId, StaffRole role) {
        this.accountId = accountId;
        this.templeId = templeId;
        this.role = role;
    }

    /** Keeps the first revocation time when called again. */
    public void revoke(Instant at) {
        if (revokedAt == null) {
            revokedAt = at;
        }
    }

    public Long getAccountId() {
        return accountId;
    }

    public Long getTempleId() {
        return templeId;
    }

    public StaffRole getRole() {
        return role;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }
}
