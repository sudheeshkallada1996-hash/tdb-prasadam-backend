package com.tdb.prasadam;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

class CancellationAndReportApiTest extends ApiTestSupport {
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    @Test
    void cancellingAnOrderFreesItsDailyLimitForAnotherOrder() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);
        limit(temple, id, 5);
        long first = orderId(order(temple, line(id, 4)));

        failed(order(temple, line(id, 2)), 409, "INSUFFICIENT_STOCK", "lines[0].quantity");
        var cancelled = cancel(temple, first);
        assertThat(cancelled.status()).isEqualTo(200);
        assertThat(cancelled.body().at("/data/status").asText()).isEqualTo("CANCELLED");
        assertThat(booked(temple, id)).isZero();
        assertThat(order(temple, line(id, 2)).status()).isEqualTo(201);
    }

    @Test
    void cancellingTwiceChangesNothingTheSecondTime() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);
        limit(temple, id, 3);
        long orderId = orderId(order(temple, line(id, 3)));

        assertThat(cancel(temple, orderId).status()).isEqualTo(200);
        var again = cancel(temple, orderId);
        assertThat(again.status()).isEqualTo(200);
        assertThat(again.body().at("/data/status").asText()).isEqualTo("CANCELLED");
        assertThat(booked(temple, id)).isZero();
    }

    @Test
    void aCollectedOrderCannotBeCancelled() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);
        long orderId = orderId(order(temple, line(id, 1)));
        jdbc.update("update orders set status = 'COLLECTED' where id = ?", orderId);

        failed(cancel(temple, orderId), 409, "ORDER_NOT_CANCELLABLE", null);
        assertThat(booked(temple, id)).isEqualTo(1L);
    }

    @Test
    void aPastDateOrderCannotBeCancelled() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);
        long orderId = orderId(order(temple, line(id, 1)));
        jdbc.update("update orders set collection_date = ? where id = ?", LocalDate.now(IST).minusDays(1), orderId);

        failed(cancel(temple, orderId), 409, "ORDER_DATE_PASSED", null);
        assertThat(jdbc.queryForObject("select status from orders where id = ?", String.class, orderId))
                .isEqualTo("CONFIRMED");
    }

    @Test
    void anotherTemplesOrderCannotBeCancelled() throws Exception {
        long temple = temple();
        long other = temple();
        long id = item(temple, "Aravana", "100", true);
        long orderId = orderId(order(temple, line(id, 1)));

        assertThat(cancel(other, orderId).status()).isEqualTo(404);
        assertThat(booked(temple, id)).isEqualTo(1L);
    }

    @Test
    void simultaneousCancelsReleaseTheUnitsOnlyOnce() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);
        limit(temple, id, 5);
        long orderId = orderId(order(temple, line(id, 5)));

        var statuses = together(10, () -> cancel(temple, orderId).status());

        assertThat(statuses).containsOnly(200);
        assertThat(booked(temple, id)).isZero();
    }

    @Test
    void reportShowsUnitsAndAmountPerItemAndLeavesOutCancelledOrders() throws Exception {
        long temple = temple();
        long aravana = item(temple, "Aravana", "100", true);
        long appam = item(temple, "Appam", "50", true);
        order(temple, line(aravana, 2) + "," + line(appam, 1));
        cancel(temple, orderId(order(temple, line(aravana, 1))));

        var report = report(temple, LocalDate.now(IST));

        assertThat(report.status()).isEqualTo(200);
        assertThat(report.body().at("/data/items/0/units").asLong()).isEqualTo(2L);
        assertThat(report.body().at("/data/items/0/amount").decimalValue()).isEqualByComparingTo("200.00");
        assertThat(report.body().at("/data/items/1/units").asLong()).isEqualTo(1L);
        assertThat(report.body().at("/data/items/1/amount").decimalValue()).isEqualByComparingTo("50.00");
        assertThat(report.body().at("/data/total").decimalValue()).isEqualByComparingTo("250.00");
    }

    @Test
    void anOrderIsCountedOnTheIndianDayItWasPlaced() throws Exception {
        long temple = temple();
        long id = item(temple, "Aravana", "100", true);
        LocalDate day = LocalDate.now(IST).minusDays(3);
        long beforeTheDay = orderId(order(temple, line(id, 1)));
        long justAfterMidnight = orderId(order(temple, line(id, 1)));
        long lastMinute = orderId(order(temple, line(id, 1)));
        long nextDay = orderId(order(temple, line(id, 1)));
        placedAt(beforeTheDay, day.minusDays(1), LocalTime.of(23, 59, 59));
        placedAt(justAfterMidnight, day, LocalTime.of(0, 15));
        placedAt(lastMinute, day, LocalTime.of(23, 59, 59));
        placedAt(nextDay, day.plusDays(1), LocalTime.MIDNIGHT);

        var report = report(temple, day);

        assertThat(report.body().at("/data/items/0/units").asLong()).isEqualTo(2L);
        assertThat(report.body().at("/data/total").decimalValue()).isEqualByComparingTo("200.00");
    }

    @Test
    void emptyDayReportsZero() throws Exception {
        long temple = temple();
        item(temple, "Aravana", "100", true);

        var report = report(temple, LocalDate.now(IST));

        assertThat(report.body().at("/data/items").size()).isZero();
        assertThat(report.body().at("/data/total").decimalValue()).isEqualByComparingTo("0");
    }

    private static long orderId(Reply reply) {
        return reply.body().at("/data/id").asLong();
    }

    private Reply cancel(long temple, long orderId) throws Exception {
        return send("POST", temple, "/orders/" + orderId + "/cancel", null);
    }

    private Reply report(long temple, LocalDate date) throws Exception {
        return send("GET", temple, "/reports/collection?date=" + date, null);
    }

    private void limit(long temple, long itemId, int limit) throws Exception {
        var reply = send("PUT", temple, "/inventory/%d/%s/limit".formatted(itemId, tomorrow()),
                "{\"dailyLimit\":" + limit + "}");
        assertThat(reply.status()).isEqualTo(200);
    }

    private long booked(long temple, long itemId) throws Exception {
        return send("GET", temple, "/inventory?date=" + tomorrow(), null).body().at("/data/0/booked").asLong();
    }

    private void placedAt(long orderId, LocalDate date, LocalTime time) {
        jdbc.update("update orders set created_at = ? where id = ?",
                Timestamp.from(ZonedDateTime.of(date, time, IST).toInstant()), orderId);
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
