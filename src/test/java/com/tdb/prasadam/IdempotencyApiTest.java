package com.tdb.prasadam;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

class IdempotencyApiTest extends ApiTestSupport {
    private static final String KEY = "retry-key-0001";

    @Test
    void aRetryWithTheSameKeyReturnsTheSameOrderAndBooksOnce() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);
        limit(temple, id, 5);

        var first = keyed(temple, KEY, line(id, 2));
        var retry = keyed(temple, KEY, line(id, 2));

        assertThat(first.status()).isEqualTo(201);
        assertThat(retry.status()).isEqualTo(201);
        assertThat(retry.body().at("/data/id").asLong()).isEqualTo(first.body().at("/data/id").asLong());
        assertThat(orderCount(temple)).isEqualTo(1L);
        assertThat(booked(temple, id)).isEqualTo(2L);
    }

    @Test
    void reusingAKeyForADifferentOrderIsRejected() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);
        limit(temple, id, 5);
        keyed(temple, KEY, line(id, 2));

        failed(keyed(temple, KEY, line(id, 3)), 422, "IDEMPOTENCY_KEY_REUSED", null);
        assertThat(orderCount(temple)).isEqualTo(1L);
        assertThat(booked(temple, id)).isEqualTo(2L);
    }

    @Test
    void aMissingOrMalformedKeyIsRejected() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);

        failed(keyed(temple, null, line(id, 1)), 400, "VALIDATION_ERROR", "Idempotency-Key");
        failed(keyed(temple, "short", line(id, 1)), 400, "VALIDATION_ERROR", "Idempotency-Key");
        assertThat(orderCount(temple)).isZero();
    }

    @Test
    void twentySimultaneousRetriesBookOnce() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);
        limit(temple, id, 50);

        var statuses = together(20, () -> keyed(temple, KEY, line(id, 1)).status());

        assertThat(statuses).containsOnly(201);
        assertThat(orderCount(temple)).isEqualTo(1L);
        assertThat(booked(temple, id)).isEqualTo(1L);
    }

    @Test
    void aFailedOrderDoesNotUseUpItsKey() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);
        limit(temple, id, 3);
        long first = orderId(keyed(temple, "key-aaaaaaaa", line(id, 2)));
        String retryKey = "key-bbbbbbbb";
        failed(keyed(temple, retryKey, line(id, 2)), 409, "INSUFFICIENT_STOCK", "lines[0].quantity");

        assertThat(cancel(temple, first).status()).isEqualTo(200);
        assertThat(keyed(temple, retryKey, line(id, 2)).status()).isEqualTo(201);
        assertThat(booked(temple, id)).isEqualTo(2L);
    }

    @Test
    void aRetryAfterCancellationReturnsTheCancelledOrderAndDoesNotBookAgain() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);
        limit(temple, id, 2);
        long orderId = orderId(keyed(temple, KEY, line(id, 2)));
        cancel(temple, orderId);

        var retry = keyed(temple, KEY, line(id, 2));

        assertThat(retry.status()).isEqualTo(201);
        assertThat(retry.body().at("/data/status").asText()).isEqualTo("CANCELLED");
        assertThat(booked(temple, id)).isZero();
    }

    @Test
    void keysAreScopedToTheTemple() throws Exception {
        long first = temple();
        long second = temple();
        long firstItem = item(first, "Aravana", "100", true);
        long secondItem = item(second, "Aravana", "100", true);

        long firstOrder = orderId(keyed(first, KEY, line(firstItem, 1)));
        long secondOrder = orderId(keyed(second, KEY, line(secondItem, 1)));

        assertThat(secondOrder).isNotEqualTo(firstOrder);
    }

    private Reply keyed(long temple, String key, String lines) throws Exception {
        Map<String, String> headers = key == null ? Map.of() : Map.of("Idempotency-Key", key);
        return send("POST", temple, "/orders", orderBody("Lakshmi Nair", "9876543210", tomorrow(), "PAMBA", lines),
                headers);
    }

    private static long orderId(Reply reply) {
        return reply.body().at("/data/id").asLong();
    }

    private Reply cancel(long temple, long orderId) throws Exception {
        return send("POST", temple, "/orders/" + orderId + "/cancel", null);
    }

    private void limit(long temple, long itemId, int limit) throws Exception {
        var reply = send("PUT", temple, "/inventory/%d/%s/limit".formatted(itemId, tomorrow()),
                "{\"dailyLimit\":" + limit + "}");
        assertThat(reply.status()).isEqualTo(200);
    }

    private long booked(long temple, long itemId) throws Exception {
        return send("GET", temple, "/inventory?date=" + tomorrow(), null).body().at("/data/0/booked").asLong();
    }

    private long orderCount(long temple) {
        return jdbc.queryForObject("select count(*) from orders where temple_id = ?", Long.class, temple);
    }

    private static List<Integer> together(int n, Callable<Integer> call) throws Exception {
        var pool = Executors.newFixedThreadPool(n);
        var start = new CountDownLatch(1);
        var futures = new ArrayList<Future<Integer>>();
        try {
            for (int i = 0; i < n; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return call.call();
                }));
            }
            start.countDown();
            var results = new ArrayList<Integer>();
            for (var future : futures) {
                results.add(future.get());
            }
            return results;
        } finally {
            pool.shutdown();
        }
    }
}
