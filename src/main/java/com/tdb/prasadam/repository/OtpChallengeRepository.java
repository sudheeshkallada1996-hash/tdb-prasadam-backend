package com.tdb.prasadam.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** One-time codes. Each change is a single statement, so simultaneous guesses cannot get extra tries. */
@Repository
public class OtpChallengeRepository {
    /** How many codes a phone was sent in a period, and when the last one was. */
    public record Sent(long count, Instant latest) {}

    public record Challenge(UUID id, byte[] codeHash) {}

    private final JdbcClient jdbc;

    public OtpChallengeRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Sent sentSince(String phone, Instant since) {
        return jdbc.sql("""
                        select count(*) as total, max(created_at) as latest
                        from otp_challenges where phone = :phone and created_at > :since""")
                .param("phone", phone)
                .param("since", Timestamp.from(since))
                .query((row, n) -> {
                    Timestamp latest = row.getTimestamp("latest");
                    return new Sent(row.getLong("total"), latest == null ? null : latest.toInstant());
                })
                .single();
    }

    /** Retires the previous code, so only the newest one works. */
    public void supersedeOpen(String phone, Instant now) {
        jdbc.sql("""
                        update otp_challenges set superseded_at = :now
                        where phone = :phone and consumed_at is null and superseded_at is null""")
                .param("now", Timestamp.from(now))
                .param("phone", phone)
                .update();
    }

    public void insert(String phone, byte[] codeHash, Instant now, Instant expiresAt) {
        jdbc.sql("""
                        insert into otp_challenges (id, phone, code_hash, created_at, expires_at)
                        values (:id, :phone, :hash, :now, :expires)""")
                .param("id", UUID.randomUUID())
                .param("phone", phone)
                .param("hash", codeHash)
                .param("now", Timestamp.from(now))
                .param("expires", Timestamp.from(expiresAt))
                .update();
    }

    /** Counts one try against the phone's open code. Empty when there is no code that can still be tried. */
    public Optional<Challenge> useAttempt(String phone, int maxAttempts, Instant now) {
        return jdbc.sql("""
                        update otp_challenges set attempts = attempts + 1
                        where phone = :phone and consumed_at is null and superseded_at is null
                          and expires_at > :now and attempts < :max
                        returning id, code_hash""")
                .param("phone", phone)
                .param("now", Timestamp.from(now))
                .param("max", maxAttempts)
                .query((row, n) -> new Challenge(row.getObject("id", UUID.class), row.getBytes("code_hash")))
                .optional();
    }

    /** True for the one caller that uses the code. */
    public boolean consume(UUID id, Instant now) {
        return jdbc.sql("""
                        update otp_challenges set consumed_at = :now
                        where id = :id and consumed_at is null and superseded_at is null""")
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update() == 1;
    }
}
