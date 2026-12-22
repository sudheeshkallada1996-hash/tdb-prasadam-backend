package com.tdb.prasadam.entity;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;

/** Opt in to optimistic locking when concurrent edits must detect stale versions. */
@MappedSuperclass
public abstract class VersionedEntity extends BaseEntity {

    @Version
    @Column(nullable = false)
    private Long version;

    public Long getVersion() {
        return version;
    }
}
