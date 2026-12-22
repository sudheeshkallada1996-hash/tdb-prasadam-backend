package com.tdb.prasadam.security;

import com.tdb.prasadam.config.AuthProperties;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/**
 * Issues short-lived signed JWTs. A token says only who the caller is. Roles are read from the
 * database on each request, so removing a role takes effect immediately.
 */
@Component
public class AccessTokens {
    static final String ISSUER = "tdb-prasadam";
    static final String AUDIENCE = "tdb-prasadam-api";

    private final JwtEncoder encoder;
    private final Duration lifetime;

    AccessTokens(JwtEncoder encoder, AuthProperties auth) {
        this.encoder = encoder;
        this.lifetime = auth.accessTokenTtl();
    }

    public String issue(Long accountId) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .audience(List.of(AUDIENCE))
                .subject(String.valueOf(accountId))
                .issuedAt(now)
                .expiresAt(now.plus(lifetime))
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public Duration lifetime() {
        return lifetime;
    }
}
