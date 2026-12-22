package com.tdb.prasadam.util;

/** Indian mobile numbers, stored as +91 followed by 10 digits. */
public final class PhoneNumbers {
    public static final String PATTERN = "(?:\\+?91|0)?[ -]?[6-9](?:[ -]?\\d){9}";
    public static final String MESSAGE = "Enter a valid 10-digit Indian mobile number";

    private PhoneNumbers() {}

    /** Expects a value that matches {@link #PATTERN}. */
    public static String normalise(String phone) {
        String digits = phone.replaceAll("\\D", "");
        return "+91" + digits.substring(digits.length() - 10);
    }
}
