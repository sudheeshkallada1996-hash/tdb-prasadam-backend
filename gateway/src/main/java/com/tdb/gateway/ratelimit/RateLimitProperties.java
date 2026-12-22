package com.tdb.gateway.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * replenishRate: requests per second each client gets back.
 * burstCapacity: requests a client can make at once after being idle.
 * trustForwardedFor: read the client IP from X-Forwarded-For. Enable only behind a trusted proxy.
 */
@ConfigurationProperties("gateway.rate-limit")
public record RateLimitProperties(int replenishRate, int burstCapacity, boolean trustForwardedFor) {

    public RateLimitProperties {
        if (replenishRate < 1 || burstCapacity < replenishRate) {
            throw new IllegalArgumentException("Burst capacity must be at least the replenish rate, and both positive");
        }
    }
}
