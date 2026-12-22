package com.tdb.prasadam.entity;

/** Roles held at one temple. An account without any is a devotee. */
public enum StaffRole {
    COUNTER_STAFF,
    MANAGER,
    FINANCE,
    /** Everything a manager can do, plus giving and removing staff roles. */
    ADMIN
}
