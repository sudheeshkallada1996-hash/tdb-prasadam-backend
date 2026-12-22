package com.tdb.prasadam.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** A collection counter such as Pamba or Sannidhanam. */
@Entity
@Table(name = "counters")
public class Counter extends VersionedEntity {

    @Column(name = "temple_id", nullable = false, updatable = false)
    private Long templeId;

    @Column(nullable = false, updatable = false, length = 32)
    private String code;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(nullable = false)
    private boolean active = true;

    protected Counter() {}

    public Counter(Long templeId, String code, String name) {
        this.templeId = templeId;
        this.code = code;
        this.name = name;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }
}
