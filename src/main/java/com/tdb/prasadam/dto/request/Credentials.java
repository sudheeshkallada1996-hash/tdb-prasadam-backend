package com.tdb.prasadam.dto.request;

/** Rules shared by every request that sets a username or password. */
public final class Credentials {
    public static final String USERNAME_PATTERN = "[A-Za-z0-9._-]{3,32}";
    public static final String USERNAME_MESSAGE = "Use 3 to 32 letters, digits, dots, dashes or underscores";
    public static final String PASSWORD_MESSAGE = "Password must be 8 to 72 characters";

    private Credentials() {}
}
