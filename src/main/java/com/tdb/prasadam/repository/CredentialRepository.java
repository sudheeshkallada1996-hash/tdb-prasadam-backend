package com.tdb.prasadam.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Usernames and password hashes. Kept out of the Account entity so a hash is never loaded by accident. */
@Repository
public class CredentialRepository {
    public record Login(Long accountId, String passwordHash) {}

    private final JdbcClient jdbc;

    public CredentialRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Counts one try before the password is checked, so parallel guesses cannot pass the limit.
     * The last allowed try locks the login. Empty when there is no such username or it is locked.
     */
    public Optional<Login> useAttempt(String username, int maxAttempts, Instant now, Instant lockUntil) {
        return jdbc.sql("""
                        update accounts
                        set failed_logins = case when failed_logins + 1 >= :max then 0 else failed_logins + 1 end,
                            locked_until = case when failed_logins + 1 >= :max then cast(:until as timestamptz) end
                        where username = :username and (locked_until is null or locked_until <= :now)
                        returning id, password_hash""")
                .param("username", username)
                .param("max", maxAttempts)
                .param("until", Timestamp.from(lockUntil))
                .param("now", Timestamp.from(now))
                .query((row, n) -> new Login(row.getLong("id"), row.getString("password_hash")))
                .optional();
    }

    public void clearAttempts(Long accountId) {
        jdbc.sql("update accounts set failed_logins = 0, locked_until = null where id = :id")
                .param("id", accountId)
                .update();
    }

    public boolean isTaken(String username) {
        return jdbc.sql("select exists(select 1 from accounts where username = :username)")
                .param("username", username)
                .query(Boolean.class)
                .single();
    }

    /** False when the account already has a login, which is then left as it is. */
    public boolean create(Long accountId, String username, String passwordHash) {
        return jdbc.sql("""
                        update accounts set username = :username, password_hash = :hash, updated_at = now()
                        where id = :id and username is null""")
                .param("username", username)
                .param("hash", passwordHash)
                .param("id", accountId)
                .update() == 1;
    }
}
