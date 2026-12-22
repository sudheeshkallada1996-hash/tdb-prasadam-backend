package com.tdb.prasadam.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Refresh sessions. Only hashes of the tokens are stored. */
@Repository
public class RefreshSessionRepository {
    private final JdbcClient jdbc;

    public RefreshSessionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(Long accountId, byte[] tokenHash, Instant now, Instant expiresAt) {
        jdbc.sql("""
                        insert into refresh_sessions (id, account_id, token_hash, created_at, expires_at)
                        values (:id, :account, :hash, :now, :expires)""")
                .param("id", UUID.randomUUID())
                .param("account", accountId)
                .param("hash", tokenHash)
                .param("now", Timestamp.from(now))
                .param("expires", Timestamp.from(expiresAt))
                .update();
    }

    /** Swaps the token in one statement and returns the account. Empty when the token is not current. */
    public Optional<Long> rotate(byte[] current, byte[] next, Instant now) {
        return jdbc.sql("""
                        update refresh_sessions
                        set previous_token_hash = token_hash, token_hash = :next, rotated_at = :now
                        where token_hash = :current and revoked_at is null and expires_at > :now
                        returning account_id""")
                .param("next", next)
                .param("now", Timestamp.from(now))
                .param("current", current)
                .query(Long.class)
                .optional();
    }

    /** Ends the session that the token belongs to, whether it is the current or the previous token. */
    public void revoke(byte[] tokenHash, Instant now) {
        jdbc.sql("""
                        update refresh_sessions set revoked_at = :now
                        where (token_hash = :hash or previous_token_hash = :hash) and revoked_at is null""")
                .param("now", Timestamp.from(now))
                .param("hash", tokenHash)
                .update();
    }

    /** A token that was already exchanged has been copied, so its session ends. */
    public boolean revokeReplayed(byte[] tokenHash, Instant now) {
        return jdbc.sql("""
                        update refresh_sessions set revoked_at = :now
                        where previous_token_hash = :hash and revoked_at is null""")
                .param("now", Timestamp.from(now))
                .param("hash", tokenHash)
                .update() == 1;
    }
}
