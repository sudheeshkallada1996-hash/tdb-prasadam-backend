package com.tdb.prasadam.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Serialises requests that share an idempotency key, so only the first one books stock. */
@Repository
public class IdempotencyLocks {
    private final JdbcClient jdbc;

    public IdempotencyLocks(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Holds the lock until the surrounding transaction ends. Other transactions on the same scope wait. */
    public void acquire(String scope) {
        jdbc.sql("select pg_advisory_xact_lock(hashtextextended(:scope, 0))")
                .param("scope", scope)
                .query().listOfRows();
    }
}
