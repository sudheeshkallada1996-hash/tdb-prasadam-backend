package com.tdb.prasadam.identity;

import com.tdb.prasadam.entity.VersionedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "accounts")
public class Account extends VersionedEntity {

    /** E.164 format, for example +919876543210. */
    @Column(nullable = false, length = 16)
    private String phone;

    /** Null until the devotee completes the profile. */
    @Column(name = "full_name", length = 120)
    private String fullName;

    @Column(nullable = false)
    private boolean active = true;

    protected Account() {}

    public Account(String phone) {
        this.phone = phone;
    }

    public String getPhone() {
        return phone;
    }

    public String getFullName() {
        return fullName;
    }

    public boolean isActive() {
        return active;
    }
}
