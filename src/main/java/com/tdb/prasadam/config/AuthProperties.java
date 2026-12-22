package com.tdb.prasadam.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Sign-in settings, under prasadam.auth. */
@ConfigurationProperties("prasadam.auth")
public record AuthProperties(String jwtSecret, Duration accessTokenTtl, Duration refreshTokenTtl, Otp otp) {

    public record Otp(Duration ttl, int maxAttempts, Duration resendAfter, int maxPerHour, String fixedCode) {}

    /** Keeps the secret and the fixed code out of logs. */
    @Override
    public String toString() {
        return "AuthProperties[hidden]";
    }
}
