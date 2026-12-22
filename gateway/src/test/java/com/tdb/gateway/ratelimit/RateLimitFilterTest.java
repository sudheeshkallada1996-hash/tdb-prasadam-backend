package com.tdb.gateway.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.net.InetSocketAddress;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.ratelimit.RateLimiter;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

class RateLimitFilterTest {
    private final RedisRateLimiter limiter = mock(RedisRateLimiter.class);
    private final GatewayFilterChain chain = mock(GatewayFilterChain.class);

    private RateLimitFilter filter(boolean trustForwardedFor) {
        return new RateLimitFilter(limiter, new RateLimitProperties(10, 20, trustForwardedFor));
    }

    private static MockServerWebExchange exchange(String ip, String requestId, String forwardedFor) {
        var request = MockServerHttpRequest.get("/api/v1/items")
                .remoteAddress(new InetSocketAddress(ip, 40000));
        if (requestId != null) {
            request.header("X-Request-Id", requestId);
        }
        if (forwardedFor != null) {
            request.header("X-Forwarded-For", forwardedFor);
        }
        return MockServerWebExchange.from(request.build());
    }

    @Test
    void anAllowedRequestGoesThroughWithTheRateLimitHeaders() {
        when(limiter.isAllowed(anyString(), anyString()))
                .thenReturn(Mono.just(new RateLimiter.Response(true, Map.of("X-RateLimit-Remaining", "19"))));
        when(chain.filter(any())).thenReturn(Mono.empty());
        var exchange = exchange("203.0.113.7", null, null);

        filter(false).filter(exchange, chain).block();

        verify(chain).filter(exchange);
        assertThat(exchange.getResponse().getHeaders().getFirst("X-RateLimit-Remaining")).isEqualTo("19");
    }

    @Test
    void aRequestOverTheLimitGets429WithTheErrorEnvelopeAndNeverReachesTheBackend() {
        when(limiter.isAllowed(anyString(), anyString()))
                .thenReturn(Mono.just(new RateLimiter.Response(false, Map.of())));
        var exchange = exchange("203.0.113.7", "req-42", null);

        filter(false).filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        String body = exchange.getResponse().getBodyAsString().block();
        assertThat(body).contains("\"code\":\"RATE_LIMITED\"").contains("\"requestId\":\"req-42\"");
        verifyNoInteractions(chain);
    }

    @Test
    void ifRedisIsDownTheRequestIsLetThrough() {
        when(limiter.isAllowed(anyString(), anyString())).thenReturn(Mono.error(new IllegalStateException("redis down")));
        when(chain.filter(any())).thenReturn(Mono.empty());
        var exchange = exchange("203.0.113.7", null, null);

        filter(false).filter(exchange, chain).block();

        verify(chain).filter(exchange);
    }

    @Test
    void theClientIsTheRemoteAddressWhenForwardedForIsNotTrusted() {
        when(limiter.isAllowed(anyString(), anyString()))
                .thenReturn(Mono.just(new RateLimiter.Response(true, Map.of())));
        when(chain.filter(any())).thenReturn(Mono.empty());

        filter(false).filter(exchange("203.0.113.7", null, "198.51.100.9"), chain).block();

        verify(limiter).isAllowed("prasadam-api", "203.0.113.7");
    }

    @Test
    void whenTrustedTheClientIsTheLastForwardedForEntryAddedByTheProxy() {
        when(limiter.isAllowed(anyString(), anyString()))
                .thenReturn(Mono.just(new RateLimiter.Response(true, Map.of())));
        when(chain.filter(any())).thenReturn(Mono.empty());

        filter(true).filter(exchange("10.0.0.2", null, "1.2.3.4, 198.51.100.9"), chain).block();

        verify(limiter).isAllowed("prasadam-api", "198.51.100.9");
    }
}
