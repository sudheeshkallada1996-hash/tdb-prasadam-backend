package com.tdb.prasadam.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tdb.prasadam.config.AuthProperties;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class SecurityConfigTest {
    private static final String SECRET = "a-secret-with-at-least-thirty-two-bytes";

    @Test
    void startupNeedsAStrongSecret() {
        for (String weak : new String[]{null, "", "too-short"}) {
            assertThatThrownBy(() -> SecurityConfig.requireSafe(settings(weak, ""), false))
                    .hasMessageContaining("JWT_SECRET");
        }
        assertThatCode(() -> SecurityConfig.requireSafe(settings(SECRET, ""), false)).doesNotThrowAnyException();
    }

    @Test
    void aFixedCodeIsRefusedOutsideLocalAndTest() {
        assertThatThrownBy(() -> SecurityConfig.requireSafe(settings(SECRET, "123456"), false))
                .hasMessageContaining("fixed OTP");
        assertThatCode(() -> SecurityConfig.requireSafe(settings(SECRET, "123456"), true))
                .doesNotThrowAnyException();
    }

    private static AuthProperties settings(String secret, String fixedCode) {
        var otp = new AuthProperties.Otp(Duration.ofMinutes(5), 5, Duration.ZERO, 5, fixedCode);
        return new AuthProperties(secret, Duration.ofMinutes(15), Duration.ofDays(30), otp);
    }
}
