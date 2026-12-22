package com.tdb.prasadam.security;

import static com.tdb.prasadam.entity.StaffRole.ADMIN;
import static com.tdb.prasadam.entity.StaffRole.COUNTER_STAFF;
import static com.tdb.prasadam.entity.StaffRole.FINANCE;
import static com.tdb.prasadam.entity.StaffRole.MANAGER;

import com.tdb.prasadam.entity.StaffRole;
import java.util.EnumSet;
import java.util.Set;

/**
 * The jobs that need a staff role, and who may do each one at a temple. This is the only place
 * that says so. Every signed-in account, with or without a role, can also see items and stock
 * and book and read its own orders.
 */
public enum Permission {
    /** Add and change items, daily limits and date limits. */
    ITEM_MANAGE(MANAGER, ADMIN),
    /** Book for any devotee's phone number, such as a walk-in. */
    ORDER_BOOK_FOR_OTHERS(COUNTER_STAFF, MANAGER, ADMIN),
    /** Read and search everyone's orders. */
    ORDER_VIEW_ALL(COUNTER_STAFF, MANAGER, FINANCE, ADMIN),
    ORDER_CANCEL(COUNTER_STAFF, MANAGER, ADMIN),
    REPORT_VIEW(MANAGER, FINANCE, ADMIN),
    /** Give and remove staff roles. */
    STAFF_MANAGE(ADMIN);

    private final Set<StaffRole> roles;

    Permission(StaffRole first, StaffRole... others) {
        this.roles = EnumSet.of(first, others);
    }

    public boolean allows(StaffRole role) {
        return roles.contains(role);
    }
}
