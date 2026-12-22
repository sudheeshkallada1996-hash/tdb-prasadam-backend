package com.tdb.prasadam.security;

import com.tdb.prasadam.entity.Account;
import com.tdb.prasadam.repository.AccountRepository;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;

/** Loads the account on every request, so a disabled account is refused at once. */
@Component
class AccountAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {
    private final AccountRepository accounts;

    AccountAuthenticationConverter(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        // The signature is already checked, so the subject is an account id that this service wrote.
        Account account = accounts.findById(Long.valueOf(jwt.getSubject()))
                .filter(Account::isActive)
                .orElseThrow(() -> new InvalidBearerTokenException("Unknown or disabled account"));
        return new AccountAuthentication(new CurrentUser(account.getId(), account.getPhone()));
    }
}
