package com.tdb.prasadam.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.tdb.prasadam.config.AuthProperties;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.util.StringUtils;

/** Every request needs a bearer token unless it is listed here as public. */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@EnableMethodSecurity
@EnableConfigurationProperties(AuthProperties.class)
public class SecurityConfig {
    private static final String[] PUBLIC_API = {
            "/api/v1/status", "/api/v1/auth/login", "/api/v1/auth/register", "/api/v1/auth/otp/request",
            "/api/v1/auth/otp/verify", "/api/v1/auth/refresh", "/api/v1/auth/logout"};
    /** The pages hold no data. Everything they show comes from the API with the reader's token. */
    private static final String[] PAGES = {"/", "/index.html", "/app.js", "/app.css"};

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, AccountAuthenticationConverter accounts,
                                    SecurityErrorHandler errors) throws Exception {
        http
                // No cookies carry identity, so there is nothing for a forged cross-site request to use.
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(PUBLIC_API).permitAll()
                        .requestMatchers(HttpMethod.GET, PAGES).permitAll()
                        // Documentation is switched off in production, where these paths return 404.
                        .requestMatchers("/actuator/health/**", "/v3/api-docs/**", "/swagger-ui/**",
                                "/swagger-ui.html").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(server -> server
                        .bearerTokenResolver(ignoringPublicPaths())
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(accounts))
                        .authenticationEntryPoint(errors)
                        .accessDeniedHandler(errors))
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(errors)
                        .accessDeniedHandler(errors));
        return http.build();
    }

    @Bean
    SecretKey jwtKey(AuthProperties auth, Environment environment) {
        requireSafe(auth, environment.acceptsProfiles(Profiles.of("(local | test) & !prod")));
        return new SecretKeySpec(auth.jwtSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtKey));
    }

    /** Checks the signature, expiry, issuer and audience. */
    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtKey) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtKey).macAlgorithm(MacAlgorithm.HS256).build();
        OAuth2TokenValidator<Jwt> audience = new JwtClaimValidator<List<String>>(JwtClaimNames.AUD,
                values -> values != null && values.contains(AccessTokens.AUDIENCE));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(AccessTokens.ISSUER), audience));
        return decoder;
    }

    /** Stops startup rather than run with a weak key or with test sign-in outside a developer machine. */
    static void requireSafe(AuthProperties auth, boolean localOrTest) {
        if (auth.jwtSecret() == null || auth.jwtSecret().getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("Set JWT_SECRET to at least 32 random characters");
        }
        if (StringUtils.hasText(auth.otp().fixedCode()) && !localOrTest) {
            throw new IllegalStateException("A fixed OTP code is allowed only in the local and test profiles");
        }
    }

    /** An expired token sent along with a sign-in or refresh call must not get that call refused. */
    private static BearerTokenResolver ignoringPublicPaths() {
        var standard = new DefaultBearerTokenResolver();
        return request -> isPublic(request) ? null : standard.resolve(request);
    }

    private static boolean isPublic(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return List.of(PUBLIC_API).contains(path);
    }
}
