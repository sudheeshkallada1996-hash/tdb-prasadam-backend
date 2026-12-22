package com.tdb.gateway.ratelimit;

import com.tdb.gateway.filter.RequestIdFilter;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Token bucket per client IP, kept in Redis so every gateway instance shares the same counts.
 * Over the limit: 429 with the same JSON error shape as the backend.
 * Redis down: the request goes through, so an outage of the limiter does not take the API down.
 */
@Component
public class RateLimitFilter implements GlobalFilter, Ordered {
    static final String ROUTE_ID = "prasadam-api";
    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    private final RedisRateLimiter limiter;
    private final boolean trustForwardedFor;

    public RateLimitFilter(RedisRateLimiter limiter, RateLimitProperties properties) {
        this.limiter = limiter;
        this.trustForwardedFor = properties.trustForwardedFor();
        var policy = new RedisRateLimiter.Config()
                .setReplenishRate(properties.replenishRate())
                .setBurstCapacity(properties.burstCapacity());
        limiter.getConfig().put(ROUTE_ID, policy);
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String client = clientKey(exchange.getRequest());
        String requestId = exchange.getRequest().getHeaders().getFirst(RequestIdFilter.HEADER);
        return limiter.isAllowed(ROUTE_ID, client)
                .map(response -> new Verdict(response.isAllowed(), response.getHeaders()))
                .onErrorResume(error -> {
                    log.warn("Rate limiter unavailable, letting request through: {}", error.toString());
                    return Mono.just(new Verdict(true, Map.of()));
                })
                .flatMap(verdict -> {
                    // Rate-limit headers go out on allowed and rejected responses alike.
                    verdict.headers().forEach((name, value) -> exchange.getResponse().getHeaders().set(name, value));
                    if (!verdict.allowed()) {
                        log.info("rate limited client={} path={}", client, exchange.getRequest().getURI().getRawPath());
                    }
                    return verdict.allowed() ? chain.filter(exchange) : reject(exchange, requestId);
                });
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 1;
    }

    /** The IP the limit counts. Taking the last X-Forwarded-For entry trusts only the proxy directly in front. */
    String clientKey(ServerHttpRequest request) {
        if (trustForwardedFor) {
            String forwarded = request.getHeaders().getFirst("X-Forwarded-For");
            if (forwarded != null) {
                String last = forwarded.substring(forwarded.lastIndexOf(',') + 1).trim();
                if (!last.isEmpty()) {
                    return last;
                }
            }
        }
        InetSocketAddress remote = request.getRemoteAddress();
        if (remote == null || remote.getAddress() == null) {
            return "unknown";
        }
        return remote.getAddress().getHostAddress();
    }

    private static Mono<Void> reject(ServerWebExchange exchange, String requestId) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        response.getHeaders().set("Retry-After", "1");
        String id = requestId != null ? requestId : UUID.randomUUID().toString();
        String body = """
                {"success":false,"code":"RATE_LIMITED","message":"Too many requests. Try again shortly.","requestId":"%s"}"""
                .formatted(id);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8))));
    }

    private record Verdict(boolean allowed, Map<String, String> headers) {}
}
