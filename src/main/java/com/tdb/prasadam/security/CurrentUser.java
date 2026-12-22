package com.tdb.prasadam.security;

import com.tdb.prasadam.util.PhoneNumbers;

/** The signed-in account. Take it in a controller with {@code @AuthenticationPrincipal}. */
public record CurrentUser(Long accountId, String phone) {

    /** Accepts any format the API accepts, such as 9876543210 or +91 98765 43210. */
    public boolean owns(String otherPhone) {
        return phone.equals(PhoneNumbers.normalise(otherPhone));
    }
}
