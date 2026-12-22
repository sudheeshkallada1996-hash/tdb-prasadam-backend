package com.tdb.prasadam.util;

/** Rules for names people type, in any script. */
public final class Names {
    /** Needs a visible letter or number, so names made only of invisible characters are rejected. */
    public static final String PATTERN = "(?=.*[\\p{L}\\p{N}])[^\\p{Cntrl}\\p{Cs}]*";
    public static final String MESSAGE = "Name must contain a letter or number and no control characters";

    private Names() {}
}
