package com.tdb.prasadam.security;

import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;

/** A request with a valid access token. Staff roles differ by temple, so there are no global authorities. */
class AccountAuthentication extends AbstractAuthenticationToken {
    private final transient CurrentUser user;

    AccountAuthentication(CurrentUser user) {
        super(List.of());
        this.user = user;
        setAuthenticated(true);
    }

    @Override
    public CurrentUser getPrincipal() {
        return user;
    }

    @Override
    public Object getCredentials() {
        return "";
    }

    /** Recorded as the creator or editor of records changed by this request. */
    @Override
    public String getName() {
        return String.valueOf(user.accountId());
    }
}
